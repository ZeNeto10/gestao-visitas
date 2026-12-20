import type { components } from '@/shared/api/schema'

type ProblemDetail = components['schemas']['ProblemDetail']
type FieldViolation = components['schemas']['FieldViolation']

/**
 * O que a tela precisa distinguir:
 *
 * - `validation`: campos inválidos, em `fieldErrors`
 * - `invalidCredentials`: e-mail ou senha incorretos no login
 * - `sessionExpired`: token ausente, inválido ou expirado
 * - `forbidden`: perfil sem permissão ou usuário desativado
 * - `rateLimited`: tentativas demais, com a espera em `retryAfterSeconds`
 * - `outdated`: o item foi alterado por outra pessoa ao mesmo tempo, e os dados da tela estão velhos
 * - `rejected`: demais recusas, como regra de negócio, conflito e item não encontrado
 * - `network`: a requisição não chegou ao servidor ou a resposta não voltou
 * - `unexpected`: erro do servidor ou resposta fora do formato combinado
 */
export type ApiErrorKind =
  | 'validation'
  | 'invalidCredentials'
  | 'sessionExpired'
  | 'forbidden'
  | 'rateLimited'
  | 'outdated'
  | 'rejected'
  | 'network'
  | 'unexpected'

interface ApiErrorDetails {
  status?: number
  fieldErrors?: Record<string, string>
  retryAfterSeconds?: number
  cause?: unknown
}

/** Falha em uma chamada à API. `message` está em português e pode ser mostrada ao usuário. */
export class ApiError extends Error {
  override readonly name = 'ApiError'
  readonly kind: ApiErrorKind
  readonly status: number | undefined
  /** Mensagem de cada campo inválido, pelo caminho do campo na requisição (ex.: `checklist[0]`). */
  readonly fieldErrors: Readonly<Record<string, string>>
  readonly retryAfterSeconds: number | undefined

  constructor(kind: ApiErrorKind, message: string, details: ApiErrorDetails = {}) {
    super(message, { cause: details.cause })
    this.kind = kind
    this.status = details.status
    this.fieldErrors = details.fieldErrors ?? {}
    this.retryAfterSeconds = details.retryAfterSeconds
  }
}

const INVALID_CREDENTIALS_TYPE = 'urn:gestao-visitas:problem:invalid-credentials'
const CONCURRENT_UPDATE_TYPE = 'urn:gestao-visitas:problem:concurrent-update'

const SESSION_EXPIRED = 'Sua sessão terminou. Entre novamente.'
const FORBIDDEN = 'Você não tem permissão para fazer isso.'
const NETWORK = 'Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente.'
const UNEXPECTED = 'O servidor não respondeu como esperado. Tente novamente em instantes.'

/**
 * Único tradutor das respostas de erro da API.
 *
 * @param body corpo já lido: o JSON, o texto quando não for JSON, ou `undefined` sem corpo
 */
export function fromResponse(response: Response, body: unknown): ApiError {
  const { status } = response
  const problem = isProblemDetail(body) ? body : undefined

  switch (status) {
    case 401:
      return problem?.type === INVALID_CREDENTIALS_TYPE
        ? new ApiError('invalidCredentials', problem.detail, { status })
        : new ApiError('sessionExpired', SESSION_EXPIRED, { status })
    case 403:
      return new ApiError('forbidden', problem?.detail ?? FORBIDDEN, { status })
    case 429: {
      const retryAfterSeconds = parseRetryAfter(response.headers.get('Retry-After'))
      return new ApiError('rateLimited', rateLimitedMessage(retryAfterSeconds), {
        status,
        retryAfterSeconds,
      })
    }
  }
  if (!problem || status >= 500) {
    return new ApiError('unexpected', problem?.detail ?? UNEXPECTED, { status })
  }
  if (problem.type === CONCURRENT_UPDATE_TYPE) {
    return new ApiError('outdated', problem.detail, { status })
  }
  const fieldErrors = toFieldErrors(problem.errors)
  return fieldErrors
    ? new ApiError('validation', problem.detail, { status, fieldErrors })
    : new ApiError('rejected', problem.detail, { status })
}

/** Falha sem resposta utilizável: a rede caiu, ou o corpo de uma resposta de sucesso não era JSON. */
export function fromException(cause: unknown): ApiError {
  return cause instanceof TypeError
    ? new ApiError('network', NETWORK, { cause })
    : new ApiError('unexpected', UNEXPECTED, { cause })
}

/** Resposta de sucesso sem o corpo que o contrato promete. */
export function missingBody(status: number): ApiError {
  return new ApiError('unexpected', UNEXPECTED, { status })
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

function isProblemDetail(body: unknown): body is ProblemDetail {
  return isObject(body) && typeof body.type === 'string' && typeof body.detail === 'string'
}

function isFieldViolation(value: unknown): value is FieldViolation {
  return isObject(value) && typeof value.field === 'string' && typeof value.message === 'string'
}

/** Um campo pode ter várias violações; a primeira basta para a pessoa corrigir. */
function toFieldErrors(errors: unknown): Record<string, string> | undefined {
  const violations = Array.isArray(errors) ? errors.filter(isFieldViolation) : []
  if (violations.length === 0) {
    return undefined
  }
  const fieldErrors: Record<string, string> = {}
  for (const { field, message } of violations) {
    fieldErrors[field] ??= message
  }
  return fieldErrors
}

/** A API envia segundos; o formato de data, também previsto no HTTP, é ignorado. */
function parseRetryAfter(header: string | null): number | undefined {
  return header !== null && /^\d+$/.test(header) ? Number(header) : undefined
}

function rateLimitedMessage(seconds: number | undefined): string {
  const wait = seconds ? `Aguarde ${formatWait(seconds)}` : 'Aguarde um pouco'
  return `Muitas tentativas. ${wait} e tente novamente.`
}

/** Arredonda para cima, para ninguém tentar cedo demais. */
function formatWait(seconds: number): string {
  const inMinutes = seconds >= 60
  return new Intl.NumberFormat('pt-BR', {
    style: 'unit',
    unit: inMinutes ? 'minute' : 'second',
    unitDisplay: 'long',
  }).format(inMinutes ? Math.ceil(seconds / 60) : seconds)
}
