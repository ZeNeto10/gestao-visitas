import { useQuery } from '@tanstack/react-query'
import { api, request } from '@/shared/api/client'
import type { components } from '@/shared/api/schema'

export type CheckInSettings = components['schemas']['CheckInSettingsResponse']

/** Raio padrão e limites do raio por loja. Sem eles, o formulário continua valendo: a API confere o raio. */
export function useCheckInSettings() {
  return useQuery({
    queryKey: ['settings', 'check-in'],
    queryFn: ({ signal }) => request(api.GET('/api/v1/settings/check-in', { signal })),
  })
}
