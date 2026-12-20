import { describe, expect, it } from 'vitest'
import { readLinkState } from '@/shared/linkState'

describe('readLinkState', () => {
  it('keeps the list with its filters and the message', () => {
    const state = { backTo: '/lojas?nome=a', notice: 'Loja cadastrada.' }
    expect(readLinkState(state, '/lojas')).toEqual(state)
  })

  it.each([
    null,
    'x',
    {},
    { backTo: 1 },
    { backTo: 'https://example.com' },
    { backTo: '/visitas' },
  ])('falls back to the list with %j', (state) => {
    expect(readLinkState(state, '/lojas')).toEqual({ backTo: '/lojas', notice: undefined })
  })
})
