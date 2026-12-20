import type { Role } from '@/features/auth/session'

export const roleLabels: Record<Role, string> = {
  ADMIN: 'Administrador',
  SUPERVISOR: 'Supervisor',
  PROMOTER: 'Promotor',
}
