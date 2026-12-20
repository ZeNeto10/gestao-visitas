import { useLocation, useNavigate } from 'react-router'
import { StoreForm } from '@/features/stores/StoreForm'
import { emptyValues } from '@/features/stores/storeFields'
import { readLinkState, type LinkState } from '@/shared/linkState'
import { useCreateStore } from '@/features/stores/useStore'
import { BackLink } from '@/shared/ui/BackLink'
import { PageHeader } from '@/shared/ui/PageHeader'

export function CreateStorePage() {
  const { backTo } = readLinkState(useLocation().state, '/lojas')
  const navigate = useNavigate()
  const create = useCreateStore()

  return (
    <>
      <PageHeader title="Nova loja" action={<BackLink to={backTo}>Voltar às lojas</BackLink>} />
      <StoreForm
        values={emptyValues}
        submitLabel="Cadastrar loja"
        pending={create.isPending}
        error={create.error}
        onSubmit={(data) => {
          create.mutate(data, {
            onSuccess: ({ id }) => {
              const state: LinkState = { backTo, notice: 'Loja cadastrada.' }
              void navigate(`/lojas/${id}`, { replace: true, state })
            },
          })
        }}
      />
    </>
  )
}
