import { describe, expect, it } from 'vitest'
import { hasFilters, parseStoreSearch, toSearchParams } from '@/features/stores/storeSearch'

const defaults = { name: '', city: '', region: '', active: true, page: 1 }
const parse = (query: string) => parseStoreSearch(new URLSearchParams(query))

describe('storeSearch', () => {
  it('keeps the search in the address', () => {
    const search = { name: 'pão & cia', city: 'São Paulo', region: 'Sul', active: false, page: 3 }

    expect(parse(toSearchParams(search).toString())).toEqual(search)
  })

  it('leaves the defaults and the extra spaces out of the address', () => {
    expect(toSearchParams(defaults).toString()).toBe('')
    expect(toSearchParams({ ...defaults, name: ' mercado ', city: '  ' }).toString()).toBe(
      'nome=mercado',
    )
  })

  it.each([
    '',
    'pagina=0',
    'pagina=-1',
    'pagina=1.5',
    'pagina=abc',
    'pagina=99999999',
    'situacao=x',
  ])('falls back to the defaults with %j', (query) => {
    expect(parse(query)).toEqual(defaults)
  })

  it('cuts a text longer than the API accepts', () => {
    expect(parse(`nome=${'a'.repeat(200)}`).name).toHaveLength(120)
  })

  it.each([
    [{}, false],
    [{ page: 2 }, false],
    [{ name: 'a' }, true],
    [{ city: 'a' }, true],
    [{ region: 'a' }, true],
    [{ active: false }, true],
  ])('tells if %j filters the list: %s', (change, expected) => {
    expect(hasFilters({ ...defaults, ...change })).toBe(expected)
  })
})
