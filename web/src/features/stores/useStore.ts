import { useMutation, useQuery, useQueryClient, type QueryClient } from '@tanstack/react-query'
import { toUpdateRequest, type StoreData } from '@/features/stores/storeFields'
import { storeKeys, type Store } from '@/features/stores/useStores'
import { api, request } from '@/shared/api/client'
import type { ApiError } from '@/shared/api/errors'

/** Sempre busca de novo ao abrir: editar a partir de dados antigos poderia desfazer a alteração de outra pessoa. */
export function useStore(id: string, enabled = true) {
  return useQuery({
    queryKey: storeKeys.detail(id),
    queryFn: ({ signal }) =>
      request(api.GET('/api/v1/stores/{id}', { signal, params: { path: { id } } })),
    staleTime: 0,
    enabled,
  })
}

export function useCreateStore() {
  const queryClient = useQueryClient()
  return useMutation<Store, ApiError, StoreData>({
    mutationFn: (body) => request(api.POST('/api/v1/stores', { body })),
    onSuccess: (store) => {
      keep(queryClient, store)
    },
  })
}

/** Envia só o que mudou em relação a `store`, a loja como foi aberta. */
export function useUpdateStore(store: Store) {
  const queryClient = useQueryClient()
  return useMutation<Store, ApiError, StoreData>({
    mutationFn: (data) =>
      request(
        api.PATCH('/api/v1/stores/{id}', {
          params: { path: { id: store.id } },
          body: toUpdateRequest(store, data),
        }),
      ),
    onSuccess: (updated) => {
      keep(queryClient, updated)
    },
  })
}

/** O resultado é o número de visitas canceladas. */
export function useDeactivateStore(store: Store) {
  const queryClient = useQueryClient()
  return useMutation<number, ApiError>({
    mutationFn: async () => {
      const path = '/api/v1/stores/{id}/deactivate'
      const result = await request(api.PATCH(path, { params: { path: { id: store.id } } }))
      return result.canceledVisits
    },
    onSuccess: () => {
      keep(queryClient, { ...store, active: false })
    },
  })
}

export function useActivateStore(store: Store) {
  const queryClient = useQueryClient()
  return useMutation<unknown, ApiError>({
    mutationFn: () =>
      request(api.PATCH('/api/v1/stores/{id}/activate', { params: { path: { id: store.id } } })),
    onSuccess: () => {
      keep(queryClient, { ...store, active: true })
    },
  })
}

function keep(queryClient: QueryClient, store: Store) {
  queryClient.setQueryData(storeKeys.detail(store.id), store)
  void queryClient.invalidateQueries({ queryKey: storeKeys.lists })
}
