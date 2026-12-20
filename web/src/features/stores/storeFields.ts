import { z } from 'zod'
import { maxLength } from '@/features/stores/storeSearch'
import type { CheckInSettings } from '@/features/stores/useCheckInSettings'
import type { Store } from '@/features/stores/useStores'
import type { components } from '@/shared/api/schema'

type CreateStoreRequest = components['schemas']['CreateStoreRequest']
type UpdateStoreRequest = components['schemas']['UpdateStoreRequest']
type State = CreateStoreRequest['state']

// prettier-ignore
export const states = [
  'AC', 'AL', 'AM', 'AP', 'BA', 'CE', 'DF', 'ES', 'GO', 'MA', 'MG', 'MS', 'MT', 'PA', 'PB', 'PE', 'PI', 'PR', 'RJ',
  'RN', 'RO', 'RR', 'RS', 'SC', 'SE', 'SP', 'TO',
] as const satisfies readonly State[]

type RadiusLimits = Pick<CheckInSettings, 'minRadiusMeters' | 'maxRadiusMeters'>

const text = (missing: string, max: number) =>
  z
    .string()
    .trim()
    .min(1, missing)
    .max(max, `Use no máximo ${String(max)} caracteres.`)

const coordinate = (name: string, limit: number) =>
  z.string().transform((value, context) => {
    const number = parseCoordinate(value, limit)
    if (number === null) {
      context.addIssue({
        code: 'custom',
        message: value.trim()
          ? `Informe um número de -${String(limit)} a ${String(limit)}.`
          : `Informe a ${name}.`,
      })
      return z.NEVER
    }
    return number
  })

const details = z.object({
  name: text('Informe o nome.', maxLength.name),
  address: text('Informe o endereço.', 200),
  city: text('Informe a cidade.', maxLength.city),
  state: z.enum([...states, '']).transform((state, context) => {
    if (state === '') {
      context.addIssue({ code: 'custom', message: 'Escolha a UF.' })
      return z.NEVER
    }
    return state
  }),
  region: text('Informe a região.', maxLength.region),
  latitude: coordinate('latitude', 90),
  longitude: coordinate('longitude', 180),
})

/**
 * Os nomes dos campos são os da API, para que os erros dela apareçam no lugar certo.
 *
 * @param limits sem eles, só se confere que o raio é um número inteiro
 */
export const storeSchema = (limits?: RadiusLimits) =>
  z.intersection(
    details,
    // À parte, para o raio ser conferido mesmo com erros nos outros campos
    z
      .object({ radiusMode: z.enum(['default', 'own']), checkInRadiusMeters: z.string() })
      .transform(({ radiusMode, checkInRadiusMeters: typed }, context) => {
        const checkInRadiusMeters = radiusMode === 'own' ? parseRadius(typed, limits) : null
        if (radiusMode === 'own' && checkInRadiusMeters === null) {
          context.addIssue({
            code: 'custom',
            path: ['checkInRadiusMeters'],
            message: limits
              ? `Informe um número inteiro de ${String(limits.minRadiusMeters)} a ${String(limits.maxRadiusMeters)}.`
              : 'Informe um número inteiro.',
          })
          return z.NEVER
        }
        // Nulo: a loja usa o raio padrão
        return { checkInRadiusMeters }
      }),
  )

/** O que está nos campos, como foi digitado. */
export interface StoreFormValues {
  name: string
  address: string
  city: string
  state: State | ''
  region: string
  latitude: string
  longitude: string
  radiusMode: 'default' | 'own'
  checkInRadiusMeters: string
}

/** Os dados já conferidos e convertidos. */
export type StoreData = z.output<ReturnType<typeof storeSchema>>

export const emptyValues: StoreFormValues = {
  name: '',
  address: '',
  city: '',
  state: '',
  region: '',
  latitude: '',
  longitude: '',
  radiusMode: 'default',
  checkInRadiusMeters: '',
}

export function toFormValues(store: Store): StoreFormValues {
  const { name, address, city, state, region, latitude, longitude, checkInRadiusMeters } = store
  return {
    name,
    address,
    city,
    state,
    region,
    latitude: String(latitude),
    longitude: String(longitude),
    radiusMode: checkInRadiusMeters === null ? 'default' : 'own',
    checkInRadiusMeters: String(checkInRadiusMeters ?? ''),
  }
}

/** Só o que mudou desde que a loja foi aberta: o que outra pessoa alterou nos demais campos é preservado. */
export function toUpdateRequest(store: Store, data: StoreData): UpdateStoreRequest {
  const moved = data.latitude !== store.latitude || data.longitude !== store.longitude
  const radius = data.checkInRadiusMeters
  return {
    ...(data.name !== store.name && { name: data.name }),
    ...(data.address !== store.address && { address: data.address }),
    ...(data.city !== store.city && { city: data.city }),
    ...(data.state !== store.state && { state: data.state }),
    ...(data.region !== store.region && { region: data.region }),
    ...(moved && { latitude: data.latitude, longitude: data.longitude }),
    ...(radius !== store.checkInRadiusMeters &&
      (radius === null ? { useDefaultCheckInRadius: true } : { checkInRadiusMeters: radius })),
  }
}

/** Aceita vírgula ou ponto. Nulo se não for um número dentro do limite. */
export function parseCoordinate(value: string, limit: number): number | null {
  const normalized = value.trim().replace(',', '.')
  if (!/^-?\d+(\.\d+)?$/.test(normalized)) {
    return null
  }
  const number = Number(normalized)
  return Math.abs(number) <= limit ? number : null
}

/** Nulo se não for um número inteiro dentro dos limites, quando eles são conhecidos. */
export function parseRadius(value: string, limits?: RadiusLimits): number | null {
  if (!/^\d+$/.test(value.trim())) {
    return null
  }
  const radius = Number(value)
  const allowed = !limits || (radius >= limits.minRadiusMeters && radius <= limits.maxRadiusMeters)
  return allowed ? radius : null
}
