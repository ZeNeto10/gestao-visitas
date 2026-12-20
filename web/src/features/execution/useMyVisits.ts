import { keepPreviousData, useQuery } from '@tanstack/react-query'
import type { MyVisitSearch } from '@/features/execution/myVisitSearch'
import { visitKeys } from '@/features/visits/useVisits'
import { api, request } from '@/shared/api/client'

/** O dia e a semana são os do servidor, no fuso da operação. */
export function useMyVisits({ period, page }: MyVisitSearch) {
  return useQuery({
    queryKey: [...visitKeys.mine, period, page],
    queryFn: ({ signal }) => {
      const params = { query: { page: page - 1 } }
      return request(
        period === 'today'
          ? api.GET('/api/v1/visits/me/today', { signal, params })
          : api.GET('/api/v1/visits/me/week', { signal, params }),
      )
    },
    placeholderData: keepPreviousData,
  })
}
