import createClient from 'openapi-fetch'
import { fromException, fromResponse, missingBody } from '@/shared/api/errors'
import type { paths } from '@/shared/api/schema'

/** Cliente com os caminhos, parâmetros e respostas do contrato da API. Use sempre com `request`. */
export const api = createClient<paths>({
  baseUrl: window.location.origin,
  // Lê o fetch a cada chamada, e não na criação do cliente, para os testes poderem interceptá-lo
  fetch: (input) => fetch(input),
})

interface ApiResult<T> {
  data?: T
  error?: unknown
  response: Response
}

/**
 * Devolve só os dados da resposta e transforma qualquer falha em `ApiError`.
 *
 * Um cancelamento não é uma falha da API e segue como veio.
 *
 * @example const store = await request(api.GET('/api/v1/stores/{id}', { params: { path: { id } } }))
 */
export async function request<T>(call: Promise<ApiResult<T>>): Promise<T> {
  let result: ApiResult<T>
  try {
    result = await call
  } catch (cause) {
    if (cause instanceof Error && cause.name === 'AbortError') {
      throw cause
    }
    throw fromException(cause)
  }
  const { data, error, response } = result
  if (!response.ok) {
    throw fromResponse(response, error)
  }
  if (response.status !== 204 && (data === undefined || data === null)) {
    throw missingBody(response.status)
  }
  return data as T
}
