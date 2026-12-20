import type { Role } from '@/features/auth/session'
import type { Visit } from '@/features/visits/useVisit'

export interface TimelineStep {
  title: string
  /** Nulo quando a API não guardou o horário. */
  at: string | null
  /** Quem fez, quando vale a pena dizer: o check-in e o check-out são sempre do promotor. */
  author?: string
  reason?: string | null
}

/** Quem está vendo. `id` falta enquanto os dados da pessoa não chegam. */
export interface Viewer {
  id: string | undefined
  role: Role | undefined
}

/** Só as etapas que já aconteceram, em ordem. */
export function timelineOf(visit: Visit, viewer: Viewer): TimelineStep[] {
  const { checkIn, checkOut, closure, dismissal, status, statusReason } = visit
  const steps: TimelineStep[] = [
    { title: 'Agendada', at: visit.createdAt, author: visit.supervisor.name },
  ]
  if (checkIn) {
    steps.push({ title: 'Check-in', at: checkIn.at })
  }
  if (checkOut) {
    steps.push({ title: 'Check-out', at: checkOut.at })
  }
  if (closure) {
    steps.push({
      title: 'Encerrada pelo supervisor',
      at: closure.at,
      author: closure.by.name,
      reason: statusReason,
    })
  }
  if (status === 'CANCELED' || status === 'MISSED') {
    steps.push({
      title: status === 'CANCELED' ? 'Cancelada' : 'Não realizada',
      at: dismissal?.at ?? null,
      author: dismissalAuthor(dismissal, viewer),
      reason: statusReason,
    })
  }
  return steps
}

/** A API informa só o id de quem cancelou ou marcou, e nada nas visitas anteriores à versão 1.1.0. */
function dismissalAuthor(dismissal: Visit['dismissal'], viewer: Viewer): string {
  if (!dismissal) {
    return 'Não informado'
  }
  if (dismissal.byId === null) {
    return 'Sistema'
  }
  if (viewer.role !== 'SUPERVISOR' || viewer.id === undefined) {
    return 'Um supervisor'
  }
  return dismissal.byId === viewer.id ? 'Você' : 'Outro supervisor'
}
