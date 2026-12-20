import { Link } from 'react-router'
import type { VisitSummary } from '@/features/visits/useVisits'
import { describePending, statusClass, visitStatuses } from '@/features/visits/visitStatus'
import type { LinkState } from '@/shared/linkState'

interface MyVisitCardsProps {
  visits: VisitSummary[]
  /** Nome da lista, para o leitor de tela. */
  label: string
  linkState: LinkState
}

/** Uma visita por cartão: no celular, cabe sem rolagem lateral e é fácil de tocar. */
export function MyVisitCards({ visits, label, linkState }: MyVisitCardsProps) {
  return (
    <ul aria-label={label} className="grid gap-3">
      {visits.map((visit) => (
        <li
          key={visit.id}
          className="relative rounded-sm border border-line bg-surface px-4 py-3 hover:border-field"
        >
          {/* O after cobre o cartão: um toque em qualquer ponto dele abre a visita */}
          <Link
            to={`/minhas-visitas/${visit.id}`}
            state={linkState}
            className="font-medium wrap-anywhere text-brand underline-offset-4 after:absolute after:inset-0 hover:underline"
          >
            {visit.store.name}
          </Link>
          <p className="wrap-anywhere text-ink-muted">
            {visit.store.address} · {visit.store.city}/{visit.store.state}
          </p>
          <p className="mt-1.5">
            <span className={statusClass[visit.status]}>{visitStatuses[visit.status].label}</span>
            {visit.closedBySupervisor && (
              <span className="text-ink-muted"> · encerrada pelo supervisor</span>
            )}
            {visit.pendingItemsCount !== null && visit.pendingItemsCount > 0 && (
              <span className="text-ink-muted"> · {describePending(visit.pendingItemsCount)}</span>
            )}
          </p>
          {visit.notes && (
            <p className="mt-1.5 line-clamp-2 wrap-anywhere text-ink-muted">{visit.notes}</p>
          )}
        </li>
      ))}
    </ul>
  )
}
