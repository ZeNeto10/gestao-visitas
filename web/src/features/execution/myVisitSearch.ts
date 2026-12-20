import { parsePage, setPage } from '@/shared/pageParam'

export type Period = 'today' | 'week'

export const periods: { value: Period; label: string }[] = [
  { value: 'today', label: 'Hoje' },
  { value: 'week', label: 'Semana' },
]

export interface MyVisitSearch {
  period: Period
  /** A partir de 1. */
  page: number
}

/** O período de hoje, o padrão, fica fora do endereço. */
export function parseMyVisitSearch(params: URLSearchParams): MyVisitSearch {
  return { period: params.get('periodo') === 'semana' ? 'week' : 'today', page: parsePage(params) }
}

export function toSearchParams({ period, page }: MyVisitSearch): URLSearchParams {
  const params = new URLSearchParams()
  if (period === 'week') params.set('periodo', 'semana')
  setPage(params, page)
  return params
}
