import { useId, useLayoutEffect, useRef, type ReactNode } from 'react'
import { Alert } from '@/shared/ui/Alert'
import { Button } from '@/shared/ui/Button'

interface ConfirmDialogProps {
  title: string
  children: ReactNode
  confirmLabel: string
  pending: boolean
  error: Error | null
  onConfirm: () => void
  onCancel: () => void
}

/**
 * Confirmação de uma ação difícil de desfazer. Mostre-o só quando for preciso: ele abre ao entrar na página.
 *
 * O `dialog` do navegador prende o foco, fecha com Esc e devolve o foco a quem o abriu.
 */
export function ConfirmDialog({
  title,
  children,
  confirmLabel,
  pending,
  error,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const textId = useId()

  // A limpeza do layout effect roda com o elemento ainda na página, a tempo de o navegador devolver o foco
  useLayoutEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => {
      element?.close()
    }
  }, [])

  return (
    <dialog
      ref={dialog}
      aria-labelledby={titleId}
      aria-describedby={textId}
      onCancel={(event) => {
        event.preventDefault()
        if (!pending) {
          onCancel()
        }
      }}
      className="m-auto w-[min(28rem,calc(100vw-2rem))] rounded-sm border border-line bg-surface p-5 text-ink backdrop:bg-ink/40"
    >
      <h2 id={titleId} className="text-base font-semibold">
        {title}
      </h2>
      <div id={textId} className="mt-2 mb-5">
        {children}
      </div>
      {error && <Alert tone="danger">{error.message}</Alert>}
      <div className="flex flex-wrap justify-end gap-3">
        <Button variant="secondary" onClick={onCancel} pending={pending}>
          Cancelar
        </Button>
        <Button variant="danger" onClick={onConfirm} pending={pending}>
          {confirmLabel}
        </Button>
      </div>
    </dialog>
  )
}
