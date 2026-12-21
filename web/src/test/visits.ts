import type { Visit } from '@/features/visits/useVisit'
import type { VisitSummary } from '@/features/visits/useVisits'
import { store } from '@/test/stores'

export const MARIA = { id: '019b0a7e-0000-7000-8000-000000000001', name: 'Maria Souza' }
export const PEDRO = { id: '019b0a7e-0000-7000-8000-000000000002', name: 'Pedro Antigo' }
export const MERCADO = store('Mercado Aurora', { id: '019b0a7e-0000-7000-8000-000000000003' })
export const CLOSED = store('Empório Fechado', { active: false })

/** Visita agendada de exemplo, na lista. */
export function visit(changes: Partial<VisitSummary> = {}): VisitSummary {
  const { id, name, address, city, state } = MERCADO
  return {
    id: crypto.randomUUID(),
    store: { id, name, address, city, state },
    promoter: MARIA,
    supervisor: { id: '2', name: 'Bruno Barbosa' },
    scheduledDate: '2026-12-21',
    status: 'SCHEDULED',
    allowedActions: [],
    notes: null,
    completedWithPendingItems: null,
    pendingItemsCount: null,
    closedBySupervisor: false,
    createdAt: '2026-12-19T15:00:00Z',
    ...changes,
  }
}

/** Visita agendada de exemplo, com o detalhe. */
export function visitDetail(changes: Partial<Visit> = {}): Visit {
  return {
    ...visit({ id: 'visita' }),
    statusReason: null,
    checklist: [],
    checkIn: null,
    checkOut: null,
    closure: null,
    dismissal: null,
    ...changes,
  }
}
