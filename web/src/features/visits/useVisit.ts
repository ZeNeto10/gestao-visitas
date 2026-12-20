import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import { visitKeys } from '@/features/visits/useVisits'
import { api, request } from '@/shared/api/client'
import type { ApiError } from '@/shared/api/errors'
import type { components } from '@/shared/api/schema'

export type Visit = components['schemas']['VisitResponse']
export type VisitAction = 'cancel' | 'miss' | 'close'

/** Sempre busca de novo ao abrir: a visita muda pelas mãos do promotor enquanto o supervisor a acompanha. */
export function useVisit(id: string) {
  return useQuery({
    queryKey: visitKeys.detail(id),
    queryFn: ({ signal }) =>
      request(api.GET('/api/v1/visits/{id}', { signal, params: { path: { id } } })),
    staleTime: 0,
  })
}

/** Recebe o motivo, já sem espaços nas pontas; vazio quando não informado. */
export function useVisitAction(id: string, action: VisitAction) {
  const queryClient = useQueryClient()
  return useMutation<Visit, ApiError, string>({
    mutationFn: (reason) => {
      const params = { path: { id } }
      const optional = { reason: reason || null }
      switch (action) {
        case 'cancel':
          return request(api.PATCH('/api/v1/visits/{id}/cancel', { params, body: { reason } }))
        case 'miss':
          return request(api.PATCH('/api/v1/visits/{id}/miss', { params, body: optional }))
        case 'close':
          return request(api.PATCH('/api/v1/visits/{id}/close', { params, body: optional }))
      }
    },
    onSuccess: (visit) => {
      keepVisit(queryClient, visit)
    },
  })
}

/** Guarda a visita como a API a devolveu e renova as listas. */
export function keepVisit(queryClient: QueryClient, visit: Visit) {
  queryClient.setQueryData(visitKeys.detail(visit.id), visit)
  void queryClient.invalidateQueries({ queryKey: visitKeys.lists })
  void queryClient.invalidateQueries({ queryKey: visitKeys.mine })
}
