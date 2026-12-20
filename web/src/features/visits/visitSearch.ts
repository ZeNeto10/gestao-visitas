import { visitStatuses, type VisitStatus } from '@/features/visits/visitStatus'
import { parsePage, setPage } from '@/shared/pageParam'

/** Filtros e página da lista de visitas, guardados no endereço. Vazio é "sem filtro". */
export interface VisitSearch {
  /** Datas no formato AAAA-MM-DD, o mesmo da API e do campo de data. */
  from: string
  to: string
  promoterId: string
  storeId: string
  status: VisitStatus | ''
  /** A partir de 1, como a pessoa vê. */
  page: number
}

export type VisitFilters = Omit<VisitSearch, 'page'>

const UUID = /^[\da-f]{8}(-[\da-f]{4}){3}-[\da-f]{12}$/i

/** O endereço pode ter sido editado à mão: um valor inválido é ignorado. */
export function parseVisitSearch(params: URLSearchParams): VisitSearch {
  const read = (key: string, valid: (value: string) => boolean) => {
    const value = params.get(key) ?? ''
    return valid(value) ? value : ''
  }
  const from = read('de', isDate)
  const slug = params.get('situacao')
  const statuses = Object.keys(visitStatuses) as VisitStatus[]
  return {
    from,
    to: read('ate', (value) => isDate(value) && value >= from),
    promoterId: read('promotor', (value) => UUID.test(value)),
    storeId: read('loja', (value) => UUID.test(value)),
    status: statuses.find((status) => visitStatuses[status].slug === slug) ?? '',
    page: parsePage(params),
  }
}

/** Só os filtros usados entram no endereço. */
export function toSearchParams(search: VisitSearch): URLSearchParams {
  const params = new URLSearchParams()
  if (search.from) params.set('de', search.from)
  if (search.to) params.set('ate', search.to)
  if (search.promoterId) params.set('promotor', search.promoterId)
  if (search.storeId) params.set('loja', search.storeId)
  if (search.status) params.set('situacao', visitStatuses[search.status].slug)
  setPage(params, search.page)
  return params
}

export function hasFilters({ from, to, promoterId, storeId, status }: VisitFilters): boolean {
  return [from, to, promoterId, storeId, status].some((value) => value !== '')
}

/** Data que existe no calendário, com o ano de quatro dígitos que a API exige. */
function isDate(value: string): boolean {
  const date = /^[1-9]\d{3}-\d{2}-\d{2}$/.test(value) ? new Date(`${value}T00:00:00Z`) : null
  return date !== null && !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value)
}
