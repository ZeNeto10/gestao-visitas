import { useQuery } from '@tanstack/react-query'
import { api, request } from '@/shared/api/client'

export function usePromoter(id: string, enabled: boolean) {
  return useQuery({
    queryKey: ['promoters', 'detail', id],
    queryFn: ({ signal }) =>
      request(api.GET('/api/v1/promoters/{id}', { signal, params: { path: { id } } })),
    enabled,
  })
}
