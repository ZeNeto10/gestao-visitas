import { useRef } from 'react'
import { Link, useSearchParams } from 'react-router'
import { useSessionState } from '@/features/auth/session'
import { StoreFilterForm } from '@/features/stores/StoreFilterForm'
import { StoreTable } from '@/features/stores/StoreTable'
import { hasFilters, parseStoreSearch, toSearchParams } from '@/features/stores/storeSearch'
import { useStores } from '@/features/stores/useStores'
import { buttonClass } from '@/shared/ui/buttonStyles'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'
import { PageHeader } from '@/shared/ui/PageHeader'
import { Pagination } from '@/shared/ui/Pagination'

export function StoresPage() {
  const [params, setParams] = useSearchParams()
  const search = parseStoreSearch(params)
  const { data, error, isPending, isFetching, isPlaceholderData, refetch } = useStores(search)
  const canManage = useSessionState().session?.role === 'SUPERVISOR'
  const backTo = `/lojas?${toSearchParams(search).toString()}`
  const summary = useRef<HTMLParagraphElement>(null)

  const pageLink = (page: number) => ({ search: toSearchParams({ ...search, page }).toString() })
  // Endereço antigo ou editado: há lojas, mas menos páginas do que a pedida
  const pastTheEnd = data !== undefined && data.page.totalElements > 0 && data.content.length === 0

  const focusSummary = () => {
    summary.current?.focus({ preventScroll: true })
  }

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

      {error && (
        <LoadError
          error={error}
          retrying={isFetching}
          onRetry={() => {
            void refetch()
          }}
        />
      )}
      {isPending && <Loading>Carregando lojas…</Loading>}

      {data && (
        <section aria-label="Resultado" aria-busy={isPlaceholderData}>
          <p ref={summary} role="status" tabIndex={-1} className="mb-2 outline-none">
            {isPlaceholderData
              ? 'Atualizando a lista…'
              : describe(data.page.totalElements, search.active, hasFilters(search))}
          </p>
          {pastTheEnd && (
            <p>
              Esta página não existe.{' '}
              <Link
                to={pageLink(data.page.totalPages)}
                onClick={focusSummary}
                className="font-medium text-brand underline underline-offset-4"
              >
                Ir para a última
              </Link>
            </p>
          )}
          <div className={isPlaceholderData ? 'opacity-60' : undefined}>
            {data.content.length > 0 && (
              <StoreTable stores={data.content} {...(canManage && { linkState: { backTo } })} />
            )}
            {!pastTheEnd && (
              <Pagination
                page={search.page}
                totalPages={data.page.totalPages}
                linkTo={pageLink}
                onNavigate={focusSummary}
              />
            )}
          </div>
        </section>
      )}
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
