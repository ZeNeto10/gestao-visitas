import { Link, useSearchParams } from 'react-router'
import { useSessionState } from '@/features/auth/session'
import { StoreFilterForm } from '@/features/stores/StoreFilterForm'
import { StoreTable } from '@/features/stores/StoreTable'
import { hasFilters, parseStoreSearch, toSearchParams } from '@/features/stores/storeSearch'
import { useStores } from '@/features/stores/useStores'
import { buttonClass } from '@/shared/ui/buttonStyles'
import { PagedResult } from '@/shared/ui/PagedResult'
import { PageHeader } from '@/shared/ui/PageHeader'

export function StoresPage() {
  const [params, setParams] = useSearchParams()
  const search = parseStoreSearch(params)
  const stores = useStores(search)
  const canManage = useSessionState().session?.role === 'SUPERVISOR'
  const backTo = `/lojas?${toSearchParams(search).toString()}`

  return (
    <>
      <PageHeader
        title="Lojas"
        action={
          canManage && (
            <Link to="/lojas/nova" state={{ backTo }} className={buttonClass()}>
              Nova loja
            </Link>
          )
        }
      />
      <StoreFilterForm
        filters={search}
        onApply={(filters) => {
          setParams(toSearchParams({ ...filters, page: 1 }))
        }}
      />

      <PagedResult
        query={stores}
        page={search.page}
        linkTo={(page) => ({ search: toSearchParams({ ...search, page }).toString() })}
        loading="Carregando lojas…"
        describe={(total) => describe(total, search.active, hasFilters(search))}
      >
        {(items) => <StoreTable stores={items} {...(canManage && { linkState: { backTo } })} />}
      </PagedResult>
    </>
  )
}

function describe(total: number, active: boolean, filtered: boolean): string {
  if (total === 0) {
    return filtered ? 'Nenhuma loja encontrada com esses filtros.' : 'Nenhuma loja ativa.'
  }
  const status = active ? 'ativa' : 'inativa'
  return total === 1 ? `1 loja ${status}` : `${total.toLocaleString('pt-BR')} lojas ${status}s`
}
