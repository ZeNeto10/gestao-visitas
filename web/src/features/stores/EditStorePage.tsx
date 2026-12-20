import { useState } from 'react'
import { useParams } from 'react-router'
import { StoreForm } from '@/features/stores/StoreForm'
import { toFormValues, toUpdateRequest } from '@/features/stores/storeFields'
import { StoreStatus } from '@/features/stores/StoreStatus'
import { useStore, useUpdateStore } from '@/features/stores/useStore'
import type { Store } from '@/features/stores/useStores'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'
import { Notice } from '@/shared/ui/Notice'
import { BackLink } from '@/shared/ui/BackLink'
import { PageHeader } from '@/shared/ui/PageHeader'
import { useArrival } from '@/shared/useArrival'

export function EditStorePage() {
  const { id = '' } = useParams()
  const { backTo, notice, notify } = useArrival('/lojas')
  const { data: store, error, isFetching, isFetchedAfterMount, refetch } = useStore(id)

  return (
    <>
      <PageHeader
        title={store?.name ?? 'Loja'}
        action={<BackLink to={backTo}>Voltar às lojas</BackLink>}
      />
      {notice.text && <Notice key={notice.count}>{notice.text}</Notice>}
      {store && isFetchedAfterMount ? (
        <>
          <StoreStatus store={store} onChange={notify} />
          <StoreEditor key={store.id} store={store} onSaved={notify} />
        </>
      ) : error ? (
        <LoadError
          error={error}
          retrying={isFetching}
          onRetry={() => {
            void refetch()
          }}
        />
      ) : (
        <Loading>Carregando a loja…</Loading>
      )}
    </>
  )
}

function StoreEditor({ store, onSaved }: { store: Store; onSaved: (message: string) => void }) {
  // A loja como foi aberta ou salva por último. Uma atualização em segundo plano não mexe no que está sendo editado
  const [saved, setSaved] = useState(store)
  const update = useUpdateStore(saved)

  return (
    <StoreForm
      values={toFormValues(saved)}
      submitLabel="Salvar alterações"
      pending={update.isPending}
      error={update.error}
      onSubmit={(data) => {
        if (Object.keys(toUpdateRequest(saved, data)).length === 0) {
          onSaved('Nada foi alterado.')
          return
        }
        update.mutate(data, {
          onSuccess: (updated) => {
            setSaved(updated)
            onSaved('Alterações salvas.')
          },
        })
      }}
    />
  )
}
