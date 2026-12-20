import type { Middleware } from 'openapi-fetch'
import { endSession, getSessionState } from '@/features/auth/session'

const BEARER = 'Bearer '

/** Envia o token em toda chamada e encerra a sessão quando a API não o aceita mais. */
export const sessionMiddleware: Middleware = {
  onRequest({ request }) {
    const { session } = getSessionState()
    if (session) {
      request.headers.set('Authorization', BEARER + session.token)
    }
    return request
  },
  onResponse({ request, response }) {
    // Sem token, como no login, um 401 não diz nada sobre a sessão
    const authorization = request.headers.get('Authorization')
    if (response.status === 401 && authorization) {
      endSession(authorization.slice(BEARER.length))
    }
  },
}
