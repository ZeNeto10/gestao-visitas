import { http, HttpResponse } from 'msw'
import { startSession, type Role } from '@/features/auth/session'
import { server } from '@/test/server'

export const users: Record<Role, { id: string; name: string; email: string; role: Role }> = {
  ADMIN: { id: '1', name: 'Alice Almeida', email: 'alice@example.com', role: 'ADMIN' },
  SUPERVISOR: { id: '2', name: 'Bruno Barbosa', email: 'bruno@example.com', role: 'SUPERVISOR' },
  PROMOTER: { id: '3', name: 'Diego Dias', email: 'diego@example.com', role: 'PROMOTER' },
}

/** Token no formato da API, sem assinatura válida: o painel não a confere. */
export function tokenWith(claims: object): string {
  const encode = (part: object) =>
    btoa(JSON.stringify(part)).replaceAll('+', '-').replaceAll('/', '_').replaceAll('=', '')
  return `${encode({ alg: 'RS256' })}.${encode(claims)}.assinatura`
}

export function tokenFor(role: Role, id = users[role].id): string {
  return tokenWith({ sub: id, roles: [role] })
}

/** Começa uma sessão como se o login tivesse acabado de acontecer. */
export function signInAs(role: Role, expiresIn = 3600) {
  server.use(http.get('/api/v1/auth/me', () => HttpResponse.json(users[role])))
  startSession({ accessToken: tokenFor(role), expiresIn })
}

export function problem(status: number, type: string, detail: string, extra: object = {}) {
  return HttpResponse.json(
    { type: `urn:gestao-visitas:problem:${type}`, title: 'Erro', status, detail, ...extra },
    { status },
  )
}
