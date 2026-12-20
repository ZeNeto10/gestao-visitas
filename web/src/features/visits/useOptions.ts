import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { api, request } from '@/shared/api/client'
import type { ComboboxOption, ComboboxResult } from '@/shared/ui/Combobox'
import { useDebounced } from '@/shared/useDebounced'

/** Opções mostradas por vez; para ver outras, a pessoa digita mais. */
const SIZE = 10

interface Found {
  options: ComboboxOption[]
  total: number
}

/** @param open só busca com a lista aberta */
export function usePromoterOptions(
  text: string,
  includeInactive: boolean,
  open: boolean,
): ComboboxResult {
  return useOptions('promoters', text, includeInactive, open, async (name, active, signal) => {
    const { content, page } = await request(
      api.GET('/api/v1/promoters', {
        signal,
        params: { query: { ...(name && { name }), active, size: SIZE } },
      }),
    )
    return {
      options: content.map((promoter) => ({
        ...promoter,
        ...(!active && { detail: 'inativo' }),
      })),
      total: page.totalElements,
    }
  })
}

/** @param open só busca com a lista aberta */
export function useStoreOptions(
  text: string,
  includeInactive: boolean,
  open: boolean,
): ComboboxResult {
  return useOptions('stores', text, includeInactive, open, async (name, active, signal) => {
    const { content, page } = await request(
      api.GET('/api/v1/stores', {
        signal,
        params: { query: { ...(name && { name }), active, size: SIZE } },
      }),
    )
    return {
      options: content.map(({ id, name: storeName, city, state }) => ({
        id,
        name: storeName,
        detail: `${city}/${state}${active ? '' : ' · inativa'}`,
      })),
      total: page.totalElements,
    }
  })
}

function useOptions(
  resource: 'promoters' | 'stores',
  text: string,
  includeInactive: boolean,
  open: boolean,
  find: (name: string, active: boolean, signal: AbortSignal) => Promise<Found>,
): ComboboxResult {
  const typed = text.trim()
  const name = useDebounced(typed)
  const { data, isError, isPending, isPlaceholderData } = useQuery({
    queryKey: [resource, 'options', includeInactive, name],
    queryFn: async ({ signal }) => {
      // A API lista ou os ativos ou os inativos
      const found = await Promise.all([
        find(name, true, signal),
        ...(includeInactive ? [find(name, false, signal)] : []),
      ])
      return {
        options: found
          .flatMap(({ options }) => options)
          .sort((a, b) => a.name.localeCompare(b.name, 'pt-BR'))
          .slice(0, SIZE),
        total: found.reduce((sum, { total }) => sum + total, 0),
      }
    },
    enabled: open,
    placeholderData: keepPreviousData,
  })
  const waiting = isPending || isPlaceholderData || name !== typed
  return {
    options: isError ? [] : (data?.options ?? []),
    hasMore: data !== undefined && data.total > data.options.length,
    status: isError && name === typed ? 'failed' : waiting ? 'loading' : 'ready',
  }
}
