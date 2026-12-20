import { keepPreviousData, useQuery } from '@tanstack/react-query'
import type { StoreSearch } from '@/features/stores/storeSearch'
import { api, request } from '@/shared/api/client'
import type { components } from '@/shared/api/schema'

export type Store = components['schemas']['StoreResponse']

export const storeKeys = {
  lists: ['stores', 'list'] as const,
  detail: (id: string) => ['stores', 'detail', id] as const,
}

/** Enquanto a próxima página ou o novo filtro carrega, a lista anterior continua na tela (`isPlaceholderData`). */
export function useStores(search: StoreSearch) {
  return useQuery({
    queryKey: [...storeKeys.lists, search],
    queryFn: ({ signal }) =>
      request(
        api.GET('/api/v1/stores', {
          signal,
          params: {
            query: {
              ...(search.name && { name: search.name }),
              ...(search.city && { city: search.city }),
              ...(search.region && { region: search.region }),
              active: search.active,
              page: search.page - 1,
            },
          },
        }),
      ),
    placeholderData: keepPreviousData,
  })
}
