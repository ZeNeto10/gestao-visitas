import { http, HttpResponse } from 'msw'
import { describe, expect, expectTypeOf, it } from 'vitest'
import { api, request } from '@/shared/api/client'
import { ApiError } from '@/shared/api/errors'
import type { components } from '@/shared/api/schema'
import { server } from '@/test/server'

const ME = '/api/v1/auth/me'
const UNEXPECTED = 'O servidor não respondeu como esperado. Tente novamente em instantes.'

function respond(response: () => Response) {
  server.use(http.get(ME, response))
}

function respondProblem(status: number, problem: object, headers?: Record<string, string>) {
  respond(() =>
    HttpResponse.json(
      {
        type: 'about:blank',
        title: 'Título',
        status,
        detail: 'Detalhe da API.',
        instance: ME,
        timestamp: '2026-12-21T12:00:00Z',
        ...problem,
      },
      { status, headers: { 'Content-Type': 'application/problem+json', ...headers } },
    ),
  )
}

async function failure(): Promise<ApiError> {
  const error: unknown = await request(api.GET(ME)).catch((cause: unknown) => cause)
  expect(error).toBeInstanceOf(ApiError)
  return error as ApiError
}

describe('success', () => {
  it('returns the typed body', async () => {
    const user = { id: '1', name: 'Maria', email: 'maria@example.com', role: 'SUPERVISOR' }
    respond(() => HttpResponse.json(user))

    const result = await request(api.GET(ME))

    expect(result).toEqual(user)
    expectTypeOf(result).toEqualTypeOf<components['schemas']['CurrentUserResponse']>()
  })

  it('accepts a 204 without body', async () => {
    server.use(http.patch('/api/v1/auth/password', () => new HttpResponse(null, { status: 204 })))

    const body = { currentPassword: 'S3nh@Forte', newPassword: 'N0va@Senha' }

    await expect(request(api.PATCH('/api/v1/auth/password', { body }))).resolves.toBeUndefined()
  })
})

describe('validation', () => {
  it('exposes the first message of each invalid field', async () => {
    respondProblem(400, {
      detail: 'Um ou mais campos são inválidos.',
      errors: [
        { field: 'email', message: 'não deve estar em branco' },
        { field: 'email', message: 'deve ser um e-mail' },
        { field: 'checklist[0]', message: 'não deve estar em branco' },
      ],
    })

    expect(await failure()).toMatchObject({
      kind: 'validation',
      status: 400,
      message: 'Um ou mais campos são inválidos.',
      fieldErrors: {
        email: 'não deve estar em branco',
        'checklist[0]': 'não deve estar em branco',
      },
    })
  })

  it.each([
    ['without errors', {}],
    ['with an empty list', { errors: [] }],
    ['with malformed errors', { errors: ['x', null, { field: 'email' }] }],
  ])('keeps the general message of a 400 %s', async (_, problem) => {
    respondProblem(400, problem)

    expect(await failure()).toMatchObject({
      kind: 'rejected',
      message: 'Detalhe da API.',
      fieldErrors: {},
    })
  })
})

describe('401', () => {
  it('asks for a new login when the token is not valid', async () => {
    respondProblem(401, {
      type: 'urn:gestao-visitas:problem:unauthenticated',
      detail: 'Token de acesso ausente, inválido ou expirado.',
    })

    expect(await failure()).toMatchObject({
      kind: 'sessionExpired',
      status: 401,
      message: 'Sua sessão terminou. Entre novamente.',
    })
  })

  it('does not mistake a wrong password for an expired session', async () => {
    respondProblem(401, {
      type: 'urn:gestao-visitas:problem:invalid-credentials',
      detail: 'E-mail ou senha inválidos.',
    })

    expect(await failure()).toMatchObject({
      kind: 'invalidCredentials',
      message: 'E-mail ou senha inválidos.',
    })
  })

  it('works without body', async () => {
    respond(() => new HttpResponse(null, { status: 401 }))

    expect((await failure()).kind).toBe('sessionExpired')
  })
})

describe('403', () => {
  it('shows the reason given by the API', async () => {
    respondProblem(403, { detail: 'Seu usuário não está mais ativo.' })

    expect(await failure()).toMatchObject({
      kind: 'forbidden',
      status: 403,
      message: 'Seu usuário não está mais ativo.',
    })
  })

  it('has its own message without body', async () => {
    respond(() => new HttpResponse(null, { status: 403 }))

    expect(await failure()).toMatchObject({
      kind: 'forbidden',
      message: 'Você não tem permissão para fazer isso.',
    })
  })
})

describe('429', () => {
  it.each([
    ['1', 1, '1 segundo'],
    ['59', 59, '59 segundos'],
    ['60', 60, '1 minuto'],
    ['61', 61, '2 minutos'],
    ['840', 840, '14 minutos'],
  ])('tells how long to wait when Retry-After is %s', async (header, seconds, wait) => {
    respondProblem(429, {}, { 'Retry-After': header })

    expect(await failure()).toMatchObject({
      kind: 'rateLimited',
      status: 429,
      retryAfterSeconds: seconds,
      message: `Muitas tentativas. Aguarde ${wait} e tente novamente.`,
    })
  })

  it.each([
    ['is missing', {}],
    ['is a date', { 'Retry-After': 'Mon, 21 Dec 2026 12:00:00 GMT' }],
  ])('asks to wait a little when Retry-After %s', async (_, headers) => {
    respondProblem(429, {}, headers)

    expect(await failure()).toMatchObject({
      retryAfterSeconds: undefined,
      message: 'Muitas tentativas. Aguarde um pouco e tente novamente.',
    })
  })
})

describe('other refusals', () => {
  it.each([404, 409, 422])('shows the reason of a %i', async (status) => {
    respondProblem(status, {})

    expect(await failure()).toMatchObject({ kind: 'rejected', status, message: 'Detalhe da API.' })
  })

  it('tells apart a change made by someone else at the same time', async () => {
    respondProblem(409, { type: 'urn:gestao-visitas:problem:concurrent-update' })

    expect(await failure()).toMatchObject({ kind: 'outdated', message: 'Detalhe da API.' })
  })
})

describe('network', () => {
  it('reports a connection failure and keeps its cause', async () => {
    respond(() => HttpResponse.error())

    const error = await failure()

    expect(error).toMatchObject({
      kind: 'network',
      status: undefined,
      message: 'Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente.',
    })
    expect(error.cause).toBeInstanceOf(TypeError)
  })

  it('does not turn a cancellation into an error message', async () => {
    respond(() => HttpResponse.json({}))
    const controller = new AbortController()
    controller.abort()

    await expect(request(api.GET(ME, { signal: controller.signal }))).rejects.toMatchObject({
      name: 'AbortError',
    })
  })
})

describe('unexpected response', () => {
  it('uses the message of the API for its internal errors', async () => {
    respondProblem(500, { detail: 'Ocorreu um erro inesperado.' })

    expect(await failure()).toMatchObject({
      kind: 'unexpected',
      status: 500,
      message: 'Ocorreu um erro inesperado.',
    })
  })

  it.each([
    ['an error without body', () => new HttpResponse(null, { status: 500 })],
    ['an HTML error page', () => HttpResponse.html('<h1>Bad Gateway</h1>', { status: 502 })],
    ['an unknown JSON', () => HttpResponse.json({ message: 'oops' }, { status: 400 })],
    ['a null JSON', () => HttpResponse.json(null, { status: 400 })],
    ['a success without body', () => new HttpResponse(null, { status: 200 })],
    ['a success with null', () => HttpResponse.json(null)],
    ['a success that is not JSON', () => HttpResponse.html('<!doctype html>')],
  ])('does not expose technical details of %s', async (_, response) => {
    respond(response)

    expect(await failure()).toMatchObject({
      kind: 'unexpected',
      message: UNEXPECTED,
      fieldErrors: {},
    })
  })
})
