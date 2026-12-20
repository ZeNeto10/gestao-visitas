import type { ReactNode } from 'react'
import { Navigate, useLocation } from 'react-router'
import { destinationAfterLogin, homeOf } from '@/app/access'
import { AccessDeniedPage } from '@/app/AccessDeniedPage'
import { useSessionState, type Role, type Session } from '@/features/auth/session'

/** Sem sessão, leva ao login e guarda a tela pedida para voltar a ela depois. */
export function RequireSession({ children }: { children: (session: Session) => ReactNode }) {
  const { session, signedOut } = useSessionState()
  const { pathname, search } = useLocation()
  if (!session) {
    return <Navigate to="/entrar" replace state={signedOut ? null : pathname + search} />
  }
  return children(session)
}

/** Tela de login: quem já tem sessão segue adiante. */
export function GuestOnly({ children }: { children: ReactNode }) {
  const { session } = useSessionState()
  const { state } = useLocation() as { state: unknown }
  return session ? <Navigate to={destinationAfterLogin(session.role, state)} replace /> : children
}

/** A API também recusa o acesso; aqui, a pessoa recebe uma explicação em vez de uma tela vazia. */
export function RequireRole({ roles, children }: { roles: readonly Role[]; children: ReactNode }) {
  const { session } = useSessionState()
  return session && roles.includes(session.role) ? children : <AccessDeniedPage />
}

export function HomeRedirect() {
  const { session } = useSessionState()
  return session && <Navigate to={homeOf(session.role)} replace />
}
