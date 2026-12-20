import { Link, useSearchParams } from 'react-router'
import { MyVisitCards } from '@/features/execution/MyVisitCards'
import {
  parseMyVisitSearch,
  periods,
  toSearchParams,
  type Period,
} from '@/features/execution/myVisitSearch'
import { useMyVisits } from '@/features/execution/useMyVisits'
import { formatDate, today } from '@/features/visits/formatDate'
import type { VisitSummary } from '@/features/visits/useVisits'
import type { LinkState } from '@/shared/linkState'
import { PagedResult } from '@/shared/ui/PagedResult'
import { PageHeader } from '@/shared/ui/PageHeader'

export function MyVisitsPage() {
  const [params] = useSearchParams()
  const search = parseMyVisitSearch(params)
  const visits = useMyVisits(search)
  const query = toSearchParams(search).toString()
  const linkState: LinkState = { backTo: query ? `/minhas-visitas?${query}` : '/minhas-visitas' }

  return (
    <>
      <PageHeader title="Minhas visitas" />
      <nav aria-label="Período" className="mb-5 grid grid-cols-2 border-b border-line md:w-72">
        {periods.map(({ value, label }) => (
          <Link
            key={value}
            to={{ search: toSearchParams({ period: value, page: 1 }).toString() }}
            aria-current={value === search.period ? 'page' : undefined}
            className="-mb-px flex min-h-11 items-center justify-center border-b-2 border-transparent font-medium text-ink-muted hover:text-ink aria-[current=page]:border-brand aria-[current=page]:text-brand"
          >
            {label}
          </Link>
        ))}
      </nav>
      <PagedResult
        query={visits}
        page={search.page}
        linkTo={(page) => ({ search: toSearchParams({ ...search, page }).toString() })}
        loading="Carregando suas visitas…"
        describe={(total) => describe(total, search.period)}
      >
        {(items) =>
          search.period === 'today' ? (
            <MyVisitCards visits={items} label="Visitas de hoje" linkState={linkState} />
          ) : (
            <Week visits={items} linkState={linkState} />
          )
        }
      </PagedResult>
    </>
  )
}

/** Um grupo por dia, na ordem em que a API os envia. */
function Week({ visits, linkState }: { visits: VisitSummary[]; linkState: LinkState }) {
  const days = new Map<string, VisitSummary[]>()
  for (const visit of visits) {
    days.set(visit.scheduledDate, [...(days.get(visit.scheduledDate) ?? []), visit])
  }
  const now = today()
  return (
    <div className="grid gap-6">
      {[...days].map(([date, ofTheDay]) => {
        const day = formatDate(date) + (date === now ? ' · hoje' : '')
        return (
          <section key={date} aria-label={day}>
            <h2 className="mb-2 font-semibold">{day}</h2>
            <MyVisitCards visits={ofTheDay} label={`Visitas de ${day}`} linkState={linkState} />
          </section>
        )
      })}
    </div>
  )
}

function describe(total: number, period: Period): string {
  const when = period === 'today' ? 'hoje' : 'nesta semana'
  if (total === 0) {
    return period === 'today' ? 'Nenhuma visita para hoje.' : 'Nenhuma visita nesta semana.'
  }
  return total === 1 ? `1 visita ${when}` : `${total.toLocaleString('pt-BR')} visitas ${when}`
}
