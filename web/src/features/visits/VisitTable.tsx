import { formatDate } from '@/features/visits/formatDate'
import type { VisitSummary } from '@/features/visits/useVisits'
import { visitStatuses, type VisitStatus } from '@/features/visits/visitStatus'

const headings = 'px-3 py-2 text-left text-xs font-medium text-ink-muted'

const statusClass: Record<VisitStatus, string> = {
  SCHEDULED: '',
  IN_PROGRESS: 'font-medium text-brand',
  COMPLETED: '',
  MISSED: 'text-danger',
  CANCELED: 'text-ink-muted',
}

/** No celular, a data e o promotor ficam junto da loja, para a tabela caber sem rolagem lateral. */
export function VisitTable({ visits }: { visits: VisitSummary[] }) {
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
          <tr key={visit.id} className="border-b border-line align-top last:border-b-0">
            <td className="px-3 py-2 whitespace-nowrap tabular-nums max-md:hidden">
              {formatDate(visit.scheduledDate)}
            </td>
            <th scope="row" className="px-3 py-2 text-left font-normal wrap-anywhere">
              <span className="block text-ink-muted tabular-nums md:hidden">
                {formatDate(visit.scheduledDate)}
              </span>
              <span className="font-medium">{visit.store.name}</span>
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
                  {visit.pendingItemsCount === 1
                    ? '1 item pendente'
                    : `${String(visit.pendingItemsCount)} itens pendentes`}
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
