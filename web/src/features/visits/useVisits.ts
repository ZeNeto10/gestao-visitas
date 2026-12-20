import { keepPreviousData, useQuery } from '@tanstack/react-query'
import type { VisitSearch } from '@/features/visits/visitSearch'
import { api, request } from '@/shared/api/client'
import type { components } from '@/shared/api/schema'

export type VisitSummary = components['schemas']['VisitSummaryResponse']

export const visitKeys = {
  lists: ['visits', 'list'] as const,
  /** Visitas do promotor logado, de hoje e da semana. */
  mine: ['visits', 'mine'] as const,
  detail: (id: string) => ['visits', 'detail', id] as const,
}

/** Enquanto a próxima página ou o novo filtro carrega, a lista anterior continua na tela (`isPlaceholderData`). */
export function useVisits(search: VisitSearch) {
  return useQuery({
    queryKey: [...visitKeys.lists, search],
    queryFn: ({ signal }) =>
      request(
        api.GET('/api/v1/visits', {
          signal,
          params: {
            query: {
              ...(search.from && { from: search.from }),
              ...(search.to && { to: search.to }),
              ...(search.promoterId && { promoterId: search.promoterId }),
              ...(search.storeId && { storeId: search.storeId }),
              ...(search.status && { status: search.status }),
              page: search.page - 1,
            },
          },
        }),
      ),
    placeholderData: keepPreviousData,
  })
}
