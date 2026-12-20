import { useQuery } from '@tanstack/react-query'
import { endSession, type Session } from '@/features/auth/session'
import { api, request } from '@/shared/api/client'
import { ApiError } from '@/shared/api/errors'

const ROLE_CHANGED = 'Seu perfil de acesso mudou. Entre novamente para continuar.'

/**
 * Dados de quem está logado, conferidos de novo quando a pessoa volta para a aba.
 *
 * O token mantém as permissões do login. Se o perfil mudou no banco ou o usuário foi desativado, a sessão termina.
 */
export function useCurrentUser({ token, role }: Session) {
  return useQuery({
    queryKey: ['currentUser', token],
    queryFn: async ({ signal }) => {
      try {
        const user = await request(api.GET('/api/v1/auth/me', { signal }))
        if (user.role !== role) {
          endSession(token, ROLE_CHANGED)
        }
        return user
      } catch (error) {
        if (error instanceof ApiError && error.kind === 'forbidden') {
          endSession(token, error.message)
        }
        throw error
      }
    },
  })
}
