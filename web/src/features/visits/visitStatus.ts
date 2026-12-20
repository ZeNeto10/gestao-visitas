import type { VisitSummary } from '@/features/visits/useVisits'

export type VisitStatus = VisitSummary['status']

interface StatusText {
  label: string
  /** No endereço da página. */
  slug: string
}

export const visitStatuses: Record<VisitStatus, StatusText> = {
  SCHEDULED: { label: 'Agendada', slug: 'agendada' },
  IN_PROGRESS: { label: 'Em andamento', slug: 'em-andamento' },
  COMPLETED: { label: 'Concluída', slug: 'concluida' },
  MISSED: { label: 'Não realizada', slug: 'nao-realizada' },
  CANCELED: { label: 'Cancelada', slug: 'cancelada' },
}
