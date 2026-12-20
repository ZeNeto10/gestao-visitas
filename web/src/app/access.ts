import { matchPath } from 'react-router'
import type { Role } from '@/features/auth/session'

export interface Section {
  path: string
  label: string
  roles: readonly Role[]
}

/**
 * Telas do menu, com quem pode abrir cada uma, conforme a matriz de permissões do backlog.
 */
export const sections: readonly Section[] = [
  { path: '/minhas-visitas', label: 'Minhas visitas', roles: ['PROMOTER'] },
  { path: '/usuarios', label: 'Usuários', roles: ['ADMIN'] },
  { path: '/visitas', label: 'Visitas', roles: ['SUPERVISOR', 'ADMIN'] },
  { path: '/lojas', label: 'Lojas', roles: ['SUPERVISOR', 'ADMIN'] },
]

export function sectionsOf(role: Role): Section[] {
  return sections.filter((section) => section.roles.includes(role))
}

const homes: Record<Role, string> = {
  ADMIN: '/usuarios',
  SUPERVISOR: '/visitas',
  PROMOTER: '/minhas-visitas',
}

export function homeOf(role: Role): string {
  return homes[role]
}

/** Para onde ir depois do login: a tela pedida antes dele, se o perfil puder abri-la, ou a inicial. */
export function destinationAfterLogin(role: Role, requested: unknown): string {
  if (typeof requested === 'string') {
    const pathname = requested.replace(/\?.*$/, '')
    const allowed = sectionsOf(role).some(({ path }) => matchPath({ path, end: false }, pathname))
    if (allowed) {
      return requested
    }
  }
  return homeOf(role)
}
