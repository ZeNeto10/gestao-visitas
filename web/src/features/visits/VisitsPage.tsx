import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { useStore } from '@/features/stores/useStore'
import { useVisits } from '@/features/visits/useVisits'
import { VisitFilterForm } from '@/features/visits/VisitFilterForm'
import { hasFilters, parseVisitSearch, toSearchParams } from '@/features/visits/visitSearch'
import { VisitTable } from '@/features/visits/VisitTable'
import { PagedResult } from '@/shared/ui/PagedResult'
import { PageHeader } from '@/shared/ui/PageHeader'

export function VisitsPage() {
  const [params, setParams] = useSearchParams()
  const search = parseVisitSearch(params)
  const { promoterId, storeId } = search
  const visits = useVisits(search)

  // O endereço só tem os ids. Os nomes vêm da escolha no filtro, das próprias visitas ou, para a loja, da API
  const [pickedNames, setNames] = useState<Partial<Record<string, string>>>({})
  const listed = visits.data?.content ?? []
  const knownStore =
    pickedNames[storeId] ?? listed.find(({ store }) => store.id === storeId)?.store.name
  const store = useStore(storeId, storeId !== '' && knownStore === undefined && !visits.isPending)
  const names = {
    promoter:
      pickedNames[promoterId] ??
      listed.find(({ promoter }) => promoter.id === promoterId)?.promoter.name ??
      'Promotor do filtro',
    store: knownStore ?? store.data?.name ?? 'Loja do filtro',
  }

  return (
    <>
      <PageHeader title="Visitas" />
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
