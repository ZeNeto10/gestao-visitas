import { useRef, useState } from 'react'
import { formatDate } from '@/features/visits/formatDate'
import { useVisitAction, type Visit, type VisitAction } from '@/features/visits/useVisit'
import type { ApiError } from '@/shared/api/errors'
import { Button } from '@/shared/ui/Button'
import { ConfirmDialog } from '@/shared/ui/ConfirmDialog'
import { TextField } from '@/shared/ui/TextField'

/** As ações do supervisor, entre as que a API permite, com o endereço do endpoint de cada uma. */
const supervisorActions: Partial<Record<Visit['allowedActions'][number], VisitAction>> = {
  CANCEL: 'cancel',
  MISS: 'miss',
  CLOSE: 'close',
}

interface ActionText {
  button: string
  question: string
  explanation: string
  result: string
  reasonRequired: boolean
}

const texts: Record<VisitAction, ActionText> = {
  cancel: {
    button: 'Cancelar visita',
    question: 'Cancelar esta visita?',
    explanation: 'O motivo fica registrado na visita. O cancelamento não pode ser desfeito.',
    result: 'Visita cancelada.',
    reasonRequired: true,
  },
  miss: {
    button: 'Marcar como não realizada',
    question: 'Marcar como não realizada?',
    explanation: 'Use quando o promotor não fez a visita. Isso não pode ser desfeito.',
    result: 'Visita marcada como não realizada.',
    reasonRequired: false,
  },
  close: {
    button: 'Encerrar visita',
    question: 'Encerrar esta visita?',
    explanation:
      'Use quando o promotor esqueceu o check-out. A visita fica concluída sem horário de check-out, e os itens não feitos do checklist ficam como pendentes. Isso não pode ser desfeito.',
    result: 'Visita encerrada.',
    reasonRequired: false,
  },
}

interface VisitActionsProps {
  visit: Visit
  /** Com a mensagem do resultado. */
  onDone: (message: string) => void
  /** Termina quando os dados chegam ou falham. */
  onReload: () => Promise<unknown>
}

/** O que o supervisor pode fazer com a visita agora, segundo a API. */
export function VisitActions({ visit, onDone, onReload }: VisitActionsProps) {
  const [confirming, setConfirming] = useState<VisitAction | null>(null)
  const actions = visit.allowedActions.flatMap((allowed) => supervisorActions[allowed] ?? [])
  // Uma visita que pode ser cancelada, mas não marcada como não realizada, ainda não chegou à data
  const missLater = actions.includes('cancel') && !actions.includes('miss')
  const close = () => {
    setConfirming(null)
  }

  return (
    <>
      {actions.length > 0 && (
        <section aria-label="Ações" className="mb-6">
          <div className="flex flex-wrap gap-3">
            {actions.map((action) => (
              <Button
                key={action}
                variant="secondary"
                onClick={() => {
                  setConfirming(action)
                }}
              >
                {texts[action].button}
              </Button>
            ))}
          </div>
          {missLater && (
            <p className="mt-2 text-xs text-ink-muted">
              A visita só pode ser marcada como não realizada a partir de{' '}
              {formatDate(visit.scheduledDate)}.
            </p>
          )}
        </section>
      )}
      {/* Fora da seção: se a visita mudar com a pergunta aberta, quem responde é a API, e não um diálogo que some */}
      {confirming && (
        <ActionDialog
          visitId={visit.id}
          action={confirming}
          onCancel={close}
          onDone={(message) => {
            close()
            onDone(message)
          }}
          onReload={async () => {
            await onReload()
            close()
          }}
        />
      )}
    </>
  )
}

interface ActionDialogProps {
  visitId: string
  action: VisitAction
  onCancel: () => void
  onDone: (message: string) => void
  onReload: () => Promise<void>
}

function ActionDialog({ visitId, action, onCancel, onDone, onReload }: ActionDialogProps) {
  const text = texts[action]
  const mutation = useVisitAction(visitId, action)
  const { error } = mutation
  const [reason, setReason] = useState('')
  const [missing, setMissing] = useState(false)
  const [reloading, setReloading] = useState(false)
  const field = useRef<HTMLInputElement>(null)
  const reasonError = missing ? 'Informe o motivo.' : error?.fieldErrors.reason

  return (
    <ConfirmDialog
      title={text.question}
      confirmLabel={text.button}
      dismissLabel="Voltar"
      pending={mutation.isPending || reloading}
      error={error && !error.fieldErrors.reason ? { message: describeError(error) } : null}
      recovery={
        error && isOutdated(error)
          ? {
              label: 'Recarregar dados',
              onClick: () => {
                setReloading(true)
                void onReload()
              },
            }
          : undefined
      }
      onCancel={onCancel}
      onConfirm={() => {
        const trimmed = reason.trim()
        if (text.reasonRequired && trimmed === '') {
          setMissing(true)
          field.current?.focus()
          return
        }
        mutation.mutate(trimmed, {
          onSuccess: () => {
            onDone(text.result)
          },
          onError: ({ fieldErrors }) => {
            if (fieldErrors.reason) field.current?.focus()
          },
        })
      }}
      fields={
        <TextField
          ref={field}
          label={text.reasonRequired ? 'Motivo' : 'Motivo (opcional)'}
          maxLength={200}
          autoComplete="off"
          required={text.reasonRequired}
          value={reason}
          error={reasonError}
          onChange={(event) => {
            setReason(event.target.value)
            setMissing(false)
          }}
        />
      }
    >
      {text.explanation}
    </ConfirmDialog>
  )
}

/** A visita mudou depois de aberta: ao mesmo tempo (409) ou antes, e a ação não cabe mais na situação dela (422). */
function isOutdated({ kind }: ApiError): boolean {
  return kind === 'outdated' || kind === 'rejected'
}

function describeError({ kind, message }: ApiError): string {
  return kind === 'outdated'
    ? 'Esta visita foi alterada por outra pessoa. Recarregue os dados para ver como ela está agora.'
    : message
}
