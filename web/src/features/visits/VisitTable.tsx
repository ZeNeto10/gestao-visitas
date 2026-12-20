import { Link } from 'react-router'
import { formatDate } from '@/features/visits/formatDate'
import type { VisitSummary } from '@/features/visits/useVisits'
import { describePending, statusClass, visitStatuses } from '@/features/visits/visitStatus'
import type { LinkState } from '@/shared/linkState'

const headings = 'px-3 py-2 text-left text-xs font-medium text-ink-muted'

interface VisitTableProps {
  visits: VisitSummary[]
  /** Vai com a pessoa até a visita, para trazê-la de volta à mesma lista. */
  linkState: LinkState
}

/** No celular, a data e o promotor ficam junto da loja, para a tabela caber sem rolagem lateral. */
export function VisitTable({ visits, linkState }: VisitTableProps) {
  return (
    <table aria-label="Visitas" className="w-full border-y border-line bg-surface md:table-fixed">
      <thead>
        <tr className="border-b border-line">
          <th scope="col" className={`${headings} w-36 max-md:hidden`}>
            Data
          </th>
          <th scope="col" className={headings}>
            Loja
          </th>
          <th scope="col" className={`${headings} w-1/4 max-md:hidden`}>
            Promotor
          </th>
          <th scope="col" className={`${headings} md:w-48`}>
            Situação
          </th>
        </tr>
      </thead>
      <tbody>
        {visits.map((visit) => (
          <tr
            key={visit.id}
            className="relative border-b border-line align-top last:border-b-0 hover:bg-canvas"
          >
            <td className="px-3 py-2 whitespace-nowrap tabular-nums max-md:hidden">
              {formatDate(visit.scheduledDate)}
            </td>
            <th scope="row" className="px-3 py-2 text-left font-normal wrap-anywhere">
              <span className="block text-ink-muted tabular-nums md:hidden">
                {formatDate(visit.scheduledDate)}
              </span>
              {/* O after cobre a linha: um clique em qualquer ponto dela abre a visita */}
              <Link
                to={`/visitas/${visit.id}`}
                state={linkState}
                aria-label={`${visit.store.name}, ${formatDate(visit.scheduledDate)}, ${visit.promoter.name}`}
                className="font-medium text-brand underline-offset-4 after:absolute after:inset-0 hover:underline"
              >
                {visit.store.name}
              </Link>
              <span className="block text-ink-muted">
                {visit.store.city}/{visit.store.state}
              </span>
              <span className="block text-ink-muted md:hidden">{visit.promoter.name}</span>
            </th>
            <td className="px-3 py-2 wrap-anywhere max-md:hidden">{visit.promoter.name}</td>
            <td className="px-3 py-2">
              <span className={statusClass[visit.status]}>{visitStatuses[visit.status].label}</span>
              {visit.pendingItemsCount !== null && visit.pendingItemsCount > 0 && (
                <span className="block text-xs text-ink-muted">
                  {describePending(visit.pendingItemsCount)}
                </span>
              )}
              {visit.closedBySupervisor && (
                <span className="block text-xs text-ink-muted">Encerrada pelo supervisor</span>
              )}
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
