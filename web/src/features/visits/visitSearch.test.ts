import { describe, expect, it } from 'vitest'
import { hasFilters, parseVisitSearch, toSearchParams } from '@/features/visits/visitSearch'

const ID = '019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92'
const defaults = {
  from: '',
  to: '',
  promoterId: '',
  storeId: '',
  status: '' as const,
  page: 1,
}
const parse = (query: string) => parseVisitSearch(new URLSearchParams(query))

describe('visitSearch', () => {
  it('keeps the search in the address', () => {
    const search = {
      from: '2026-12-01',
      to: '2026-12-31',
      promoterId: ID,
      storeId: ID,
      status: 'MISSED' as const,
      page: 2,
    }
    const query = toSearchParams(search).toString()

    expect(query).toBe(
      `de=2026-12-01&ate=2026-12-31&promotor=${ID}&loja=${ID}&situacao=nao-realizada&pagina=2`,
    )
    expect(parse(query)).toEqual(search)
    expect(toSearchParams(defaults).toString()).toBe('')
  })

  it.each([
    'de=2026-02-30',
    'de=2026-13-01',
    'de=21/12/2026',
    'ate=0026-01-01',
    'promotor=1',
    `loja=${ID}0`,
    'situacao=SCHEDULED',
    'pagina=0',
  ])('ignores %j', (query) => {
    expect(parse(query)).toEqual(defaults)
  })

  it('ignores an end before the start', () => {
    expect(parse('de=2026-12-10&ate=2026-12-09')).toEqual({ ...defaults, from: '2026-12-10' })
    expect(parse('de=2026-12-10&ate=2026-12-10').to).toBe('2026-12-10')
  })

  it('tells if there is a filter', () => {
    expect(hasFilters(defaults)).toBe(false)
    expect(hasFilters({ ...defaults, storeId: ID })).toBe(true)
  })
})
