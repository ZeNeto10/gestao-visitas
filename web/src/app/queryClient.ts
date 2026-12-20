import { QueryClient } from '@tanstack/react-query'
import { getSessionState, subscribeToSession } from '@/features/auth/session'
import { ApiError } from '@/shared/api/errors'

const MAX_RETRIES = 2

/** Só repete o que pode dar certo na próxima vez: uma recusa da API daria o mesmo resultado. */
export function shouldRetry(failures: number, error: Error): boolean {
  const refused = error instanceof ApiError && !['network', 'unexpected'].includes(error.kind)
  return !refused && failures < MAX_RETRIES
}

/** Os dados de uma sessão são descartados quando ela termina, para não aparecerem para quem entrar depois. */
export function createQueryClient(): QueryClient {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: shouldRetry, staleTime: 30_000 } },
  })
  subscribeToSession(() => {
    if (!getSessionState().session) {
      queryClient.clear()
    }
  })
  return queryClient
}
