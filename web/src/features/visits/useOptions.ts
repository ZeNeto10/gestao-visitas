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
  return useOptions(['promoters', 'options', includeInactive], text, open, async (name, signal) => {
    const find = async (active: boolean): Promise<Found> => {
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
    }
    // A API lista ou os ativos ou os inativos
    const found = await Promise.all(includeInactive ? [find(true), find(false)] : [find(true)])
    return {
      options: found
        .flatMap(({ options }) => options)
        .sort((a, b) => a.name.localeCompare(b.name, 'pt-BR'))
        .slice(0, SIZE),
      total: found.reduce((sum, { total }) => sum + total, 0),
    }
  })
}

/** @param open só busca com a lista aberta */
export function useStoreOptions(text: string, open: boolean): ComboboxResult {
  return useOptions(['stores', 'options'], text, open, async (name, signal) => {
    const { content, page } = await request(
      api.GET('/api/v1/stores', {
        signal,
        params: { query: { ...(name && { name }), size: SIZE } },
      }),
    )
    return {
      options: content.map(({ id, name: storeName, city, state }) => ({
        id,
        name: storeName,
        detail: `${city}/${state}`,
      })),
      total: page.totalElements,
    }
  })
}

function useOptions(
  key: readonly unknown[],
  text: string,
  open: boolean,
  find: (name: string, signal: AbortSignal) => Promise<Found>,
): ComboboxResult {
  const typed = text.trim()
  const name = useDebounced(typed)
  const { data, isError, isPending, isPlaceholderData } = useQuery({
    queryKey: [...key, name],
    queryFn: ({ signal }) => find(name, signal),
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
