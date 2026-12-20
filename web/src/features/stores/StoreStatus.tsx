import { useState } from 'react'
import { useActivateStore, useDeactivateStore } from '@/features/stores/useStore'
import type { Store } from '@/features/stores/useStores'
import { Alert } from '@/shared/ui/Alert'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'

interface StoreStatusProps {
  store: Store
  /** Com a mensagem do resultado. */
  onChange: (message: string) => void
}

/** Situação da loja, com a desativação e a reativação. */
export function StoreStatus({ store, onChange }: StoreStatusProps) {
  const [confirming, setConfirming] = useState(false)
  const deactivate = useDeactivateStore(store)
  const activate = useActivateStore(store)

  return (
    <section aria-label="Situação da loja" className="mb-6">
      {activate.error && <Alert tone="danger">{activate.error.message}</Alert>}
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <p>
          Situação: <strong className="font-medium">{store.active ? 'Ativa' : 'Inativa'}</strong>
        </p>
        {store.active ? (
          <Button
            variant="secondary"
            onClick={() => {
              deactivate.reset()
              setConfirming(true)
            }}
          >
            Desativar loja
          </Button>
        ) : (
          <Button
            variant="secondary"
            pending={activate.isPending}
            onClick={() => {
              activate.mutate(undefined, {
                onSuccess: () => {
                  onChange('Loja reativada. As visitas canceladas na desativação não voltam.')
                },
              })
            }}
          >
            Reativar loja
          </Button>
        )}
      </div>

      {confirming && (
        <ConfirmDialog
          title="Desativar esta loja?"
          confirmLabel="Desativar"
          pending={deactivate.isPending}
          error={deactivate.error}
          onCancel={() => {
            setConfirming(false)
          }}
          onConfirm={() => {
            deactivate.mutate(undefined, {
              onSuccess: (canceledVisits) => {
                setConfirming(false)
                onChange(`Loja desativada. ${describeCanceled(canceledVisits)}`)
              },
            })
          }}
        >
          As visitas agendadas de hoje em diante serão canceladas. Reativar a loja depois não as
          restaura.
        </ConfirmDialog>
      )}
    </section>
  )
}

function describeCanceled(count: number): string {
  switch (count) {
    case 0:
      return 'Nenhuma visita foi cancelada.'
    case 1:
      return '1 visita foi cancelada.'
    default:
      return `${count.toLocaleString('pt-BR')} visitas foram canceladas.`
  }
}
