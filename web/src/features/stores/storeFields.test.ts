import { describe, expect, it } from 'vitest'
import {
  emptyValues,
  parseCoordinate,
  storeSchema,
  toFormValues,
  toUpdateRequest,
  type StoreFormValues,
} from '@/features/stores/storeFields'
import { checkInSettings, store } from '@/test/stores'

const schema = storeSchema(checkInSettings)

const filled: StoreFormValues = {
  name: ' Mercado ',
  address: 'Rua A, 1',
  city: 'São Paulo',
  state: 'SP',
  region: 'Centro',
  latitude: '-23,5',
  longitude: '-46.6',
  radiusMode: 'default',
  checkInRadiusMeters: 'ignorado',
}

function messages(values: StoreFormValues) {
  const { error } = schema.safeParse(values)
  return Object.fromEntries(
    (error?.issues ?? []).map(({ path, message }) => [path.join('.'), message]),
  )
}

describe('store fields', () => {
  it('become the data the API expects', () => {
    expect(schema.parse(filled)).toEqual({
      name: 'Mercado',
      address: 'Rua A, 1',
      city: 'São Paulo',
      state: 'SP',
      region: 'Centro',
      latitude: -23.5,
      longitude: -46.6,
      checkInRadiusMeters: null,
    })
    expect(
      schema.parse({ ...filled, radiusMode: 'own', checkInRadiusMeters: ' 250 ' }),
    ).toMatchObject({ checkInRadiusMeters: 250 })
  })

  it('are all checked at once', () => {
    expect(messages({ ...emptyValues, radiusMode: 'own' })).toEqual({
      name: 'Informe o nome.',
      address: 'Informe o endereço.',
      city: 'Informe a cidade.',
      state: 'Escolha a UF.',
      region: 'Informe a região.',
      latitude: 'Informe a latitude.',
      longitude: 'Informe a longitude.',
      checkInRadiusMeters: 'Informe um número inteiro de 50 a 1000.',
    })
    expect(messages({ ...filled, name: 'a'.repeat(121), latitude: '91', longitude: 'x' })).toEqual({
      name: 'Use no máximo 120 caracteres.',
      latitude: 'Informe um número de -90 a 90.',
      longitude: 'Informe um número de -180 a 180.',
    })
  })

  it.each([
    ['49', false],
    ['50', true],
    ['1000', true],
    ['1001', false],
    ['99.5', false],
    ['-100', false],
    ['1e2', false],
  ])('accept %s as a radius: %s', (checkInRadiusMeters, valid) => {
    const result = schema.safeParse({ ...filled, radiusMode: 'own', checkInRadiusMeters })
    expect(result.success).toBe(valid)
  })

  it('follow the limits of the API', () => {
    const own = (checkInRadiusMeters: string) => ({
      ...filled,
      radiusMode: 'own' as const,
      checkInRadiusMeters,
    })
    const wider = storeSchema({ minRadiusMeters: 20, maxRadiusMeters: 2000 })
    expect(wider.safeParse(own('2000')).success).toBe(true)
    expect(wider.safeParse(own('2001')).error?.issues[0]?.message).toBe(
      'Informe um número inteiro de 20 a 2000.',
    )

    // Limites desconhecidos: quem confere é a API
    expect(storeSchema().safeParse(own('2001')).success).toBe(true)
    expect(storeSchema().safeParse(own('abc')).error?.issues[0]?.message).toBe(
      'Informe um número inteiro.',
    )
  })

  it.each([
    ['-23.561414', -23.561414],
    [' -23,5 ', -23.5],
    ['0', 0],
    ['90', 90],
    ['90.1', null],
    ['', null],
    ['-', null],
    ['1.2.3', null],
    ['23° S', null],
  ])('read the coordinate %j as %s', (text, expected) => {
    expect(parseCoordinate(text, 90)).toBe(expected)
  })
})

describe('update request', () => {
  const own = store('Mercado', { checkInRadiusMeters: 200, effectiveCheckInRadiusMeters: 200 })
  const change = (base: typeof own, changes: Partial<StoreFormValues>) =>
    toUpdateRequest(base, schema.parse({ ...toFormValues(base), ...changes }))

  it('is empty when nothing changed', () => {
    expect(change(own, {})).toEqual({})
    expect(change(store('Mercado'), {})).toEqual({})
  })

  it('has only what changed', () => {
    expect(change(own, { name: 'Empório' })).toEqual({ name: 'Empório' })
    expect(change(own, { address: 'B', city: 'C', state: 'RJ', region: 'D' })).toEqual({
      address: 'B',
      city: 'C',
      state: 'RJ',
      region: 'D',
    })
  })

  it('always sends the coordinates together', () => {
    expect(change(own, { latitude: '-22' })).toEqual({ latitude: -22, longitude: own.longitude })
    expect(change(own, { longitude: '-43' })).toEqual({ latitude: own.latitude, longitude: -43 })
  })

  it('asks for the default radius explicitly', () => {
    expect(change(own, { radiusMode: 'default' })).toEqual({ useDefaultCheckInRadius: true })
    expect(change(own, { checkInRadiusMeters: '300' })).toEqual({ checkInRadiusMeters: 300 })
    expect(change(store('Mercado'), { radiusMode: 'own', checkInRadiusMeters: '100' })).toEqual({
      checkInRadiusMeters: 100,
    })
  })
})
