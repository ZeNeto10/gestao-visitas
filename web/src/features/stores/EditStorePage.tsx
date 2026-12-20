import { useEffect, useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router'
import { BackToStores } from '@/features/stores/BackToStores'
import { StoreForm } from '@/features/stores/StoreForm'
import { toFormValues, toUpdateRequest } from '@/features/stores/storeFields'
import { readLinkState } from '@/features/stores/storeLinkState'
import { StoreStatus } from '@/features/stores/StoreStatus'
import { useStore, useUpdateStore } from '@/features/stores/useStore'
import type { Store } from '@/features/stores/useStores'
import { ApiError } from '@/shared/api/errors'
import { Alert } from '@/shared/ui/Alert'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'
import { Notice } from '@/shared/ui/Notice'
import { PageHeader } from '@/shared/ui/PageHeader'

export function EditStorePage() {
  const { id = '' } = useParams()
  const { pathname, state } = useLocation() as { pathname: string; state: unknown }
  const navigate = useNavigate()
  const { backTo, notice: arrivalNotice } = readLinkState(state)
  const [notice, setNotice] = useState({ count: 0, text: arrivalNotice })
  const { data: store, error, isFetching, isFetchedAfterMount, refetch } = useStore(id)

  // A mensagem de chegada vale uma vez: sem isso, voltaria a aparecer ao recarregar a página
  useEffect(() => {
    if (arrivalNotice) {
      void navigate(pathname, { replace: true, state: { backTo } })
    }
  }, [arrivalNotice, backTo, navigate, pathname])

  const notify = (text: string) => {
    setNotice(({ count }) => ({ count: count + 1, text }))
  }

  return (
    <>
      <PageHeader title={store?.name ?? 'Loja'} action={<BackToStores to={backTo} />} />
      {notice.text && <Notice key={notice.count}>{notice.text}</Notice>}
      {store && isFetchedAfterMount ? (
        <>
          <StoreStatus store={store} onChange={notify} />
          <StoreEditor key={store.id} store={store} onSaved={notify} />
        </>
      ) : error ? (
        <StoreLoadError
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

/** Insistir não adianta se a API recusou o pedido, como em uma loja que não existe. */
function StoreLoadError(props: { error: Error; retrying: boolean; onRetry: () => void }) {
  const refused = props.error instanceof ApiError && props.error.kind === 'rejected'
  return refused ? <Alert tone="danger">{props.error.message}</Alert> : <LoadError {...props} />
}

function StoreEditor({ store, onSaved }: { store: Store; onSaved: (message: string) => void }) {
  // A loja como foi aberta ou salva por último. Uma atualização em segundo plano não mexe no que está sendo editado
  const [saved, setSaved] = useState(store)
  const update = useUpdateStore(saved)

  return (
    <StoreForm
      values={toFormValues(saved)}
      {...(saved.checkInRadiusMeters === null && {
        defaultRadius: saved.effectiveCheckInRadiusMeters,
      })}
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
