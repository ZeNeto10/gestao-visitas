import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router'
import { useSessionState } from '@/features/auth/session'
import { useStore } from '@/features/stores/useStore'
import { usePromoter } from '@/features/visits/usePromoter'
import { useVisits } from '@/features/visits/useVisits'
import { VisitFilterForm } from '@/features/visits/VisitFilterForm'
import { hasFilters, parseVisitSearch, toSearchParams } from '@/features/visits/visitSearch'
import { VisitTable } from '@/features/visits/VisitTable'
import { readLinkState } from '@/shared/linkState'
import { buttonClass } from '@/shared/ui/buttonStyles'
import { Notice } from '@/shared/ui/Notice'
import { PagedResult } from '@/shared/ui/PagedResult'
import { PageHeader } from '@/shared/ui/PageHeader'

/** O roteador declara o estado como `any`. */
type LocationWithState = Omit<ReturnType<typeof useLocation>, 'state'> & { state: unknown }

export function VisitsPage() {
  const [params, setParams] = useSearchParams()
  const search = parseVisitSearch(params)
  const { promoterId, storeId } = search
  const visits = useVisits(search)

  // O endereço só tem os ids. Os nomes vêm da escolha no filtro, das próprias visitas ou da API
  const [pickedNames, setNames] = useState<Partial<Record<string, string>>>({})
  const listed = visits.data?.content ?? []
  const promoterName =
    pickedNames[promoterId] ??
    listed.find(({ promoter }) => promoter.id === promoterId)?.promoter.name
  const storeName =
    pickedNames[storeId] ?? listed.find(({ store }) => store.id === storeId)?.store.name
  const unknown = (id: string, name: string | undefined) =>
    id !== '' && name === undefined && !visits.isPending
  const promoter = usePromoter(promoterId, unknown(promoterId, promoterName))
  const store = useStore(storeId, unknown(storeId, storeName))
  const names = {
    promoter: promoterName ?? nameOf(promoter, 'Promotor do filtro'),
    store: storeName ?? nameOf(store, 'Loja do filtro'),
  }

  const canManage = useSessionState().session?.role === 'SUPERVISOR'
  const backTo = `/visitas?${toSearchParams(search).toString()}`
  const { pathname, search: query, state } = useLocation() as LocationWithState
  const navigate = useNavigate()
  const { notice: arrivalNotice } = readLinkState(state, '/visitas')
  const [notice] = useState(arrivalNotice)

  // A mensagem de chegada vale uma vez: sem isso, voltaria a aparecer ao recarregar a página
  useEffect(() => {
    if (arrivalNotice) {
      void navigate(pathname + query, { replace: true })
    }
  }, [arrivalNotice, navigate, pathname, query])

  return (
    <>
      <PageHeader
        title="Visitas"
        action={
          canManage && (
            <Link to="/visitas/nova" state={{ backTo }} className={buttonClass()}>
              Agendar visita
            </Link>
          )
        }
      />
      {notice && <Notice>{notice}</Notice>}
      <VisitFilterForm
        filters={search}
        names={names}
        onApply={(filters, picked) => {
          setNames((known) => {
            const named = Object.entries(picked).filter(([id, name]) => id && name)
            return { ...known, ...Object.fromEntries(named) }
          })
          setParams(toSearchParams({ ...filters, page: 1 }))
        }}
      />
      <PagedResult
        query={visits}
        page={search.page}
        linkTo={(page) => ({ search: toSearchParams({ ...search, page }).toString() })}
        loading="Carregando visitas…"
        describe={(total) => describe(total, hasFilters(search))}
      >
        {(items) => <VisitTable visits={items} />}
      </PagedResult>
    </>
  )
}

function describe(total: number, filtered: boolean): string {
  if (total === 0) {
    return filtered ? 'Nenhuma visita encontrada com esses filtros.' : 'Nenhuma visita cadastrada.'
  }
  return total === 1 ? '1 visita' : `${total.toLocaleString('pt-BR')} visitas`
}

/** @param fallback para quando a API não conhece o id, como o de quem deixou de ser promotor */
function nameOf(
  { data, isError }: { data: { name: string } | undefined; isError: boolean },
  fallback: string,
): string {
  return data?.name ?? (isError ? fallback : 'Carregando…')
}
