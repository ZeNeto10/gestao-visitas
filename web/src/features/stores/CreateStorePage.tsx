import { useLocation, useNavigate } from 'react-router'
import { BackToStores } from '@/features/stores/BackToStores'
import { StoreForm } from '@/features/stores/StoreForm'
import { emptyValues } from '@/features/stores/storeFields'
import { readLinkState, type StoreLinkState } from '@/features/stores/storeLinkState'
import { useCreateStore } from '@/features/stores/useStore'
import { PageHeader } from '@/shared/ui/PageHeader'

export function CreateStorePage() {
  const { backTo } = readLinkState(useLocation().state)
  const navigate = useNavigate()
  const create = useCreateStore()

  return (
    <>
      <PageHeader title="Nova loja" action={<BackToStores to={backTo} />} />
      <StoreForm
        values={emptyValues}
        submitLabel="Cadastrar loja"
        pending={create.isPending}
        error={create.error}
        onSubmit={(data) => {
          create.mutate(data, {
            onSuccess: ({ id }) => {
              const state: StoreLinkState = { backTo, notice: 'Loja cadastrada.' }
              void navigate(`/lojas/${id}`, { replace: true, state })
            },
          })
        }}
      />
    </>
  )
}
