/** Filtros e página da lista de lojas, guardados no endereço para sobreviver ao F5, ao "voltar" e ao envio do link. */
export interface StoreSearch {
  name: string
  city: string
  region: string
  active: boolean
  /** A partir de 1, como a pessoa vê. */
  page: number
}

export type StoreFilters = Omit<StoreSearch, 'page'>

/** Limites da API. */
export const maxLength = { name: 120, city: 100, region: 60 }

/** O endereço pode ter sido editado à mão: um valor inválido vira o padrão. */
export function parseStoreSearch(params: URLSearchParams): StoreSearch {
  const text = (key: string, max: number) => (params.get(key) ?? '').trim().slice(0, max)
  const page = params.get('pagina') ?? ''
  return {
    name: text('nome', maxLength.name),
    city: text('cidade', maxLength.city),
    region: text('regiao', maxLength.region),
    active: params.get('situacao') !== 'inativas',
    page: /^[1-9]\d{0,5}$/.test(page) ? Number(page) : 1,
  }
}

/** Só o que difere do padrão entra no endereço. */
export function toSearchParams({ name, city, region, active, page }: StoreSearch): URLSearchParams {
  const params = new URLSearchParams()
  if (name.trim()) params.set('nome', name.trim())
  if (city.trim()) params.set('cidade', city.trim())
  if (region.trim()) params.set('regiao', region.trim())
  if (!active) params.set('situacao', 'inativas')
  if (page > 1) params.set('pagina', String(page))
  return params
}

export function hasFilters({ name, city, region, active }: StoreFilters): boolean {
  return name !== '' || city !== '' || region !== '' || !active
}
