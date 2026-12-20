import { useRef } from 'react'
import {
  useFieldArray,
  type Control,
  type FieldErrors,
  type UseFormRegister,
} from 'react-hook-form'
import type { ScheduleFormValues } from '@/features/visits/scheduleFields'
import { Button } from '@/shared/ui/Button'
import { TextField } from '@/shared/ui/TextField'

/** Limites da API. */
const MAX_ITEMS = 50
const MAX_LENGTH = 200

interface ChecklistFieldsProps {
  control: Control<ScheduleFormValues>
  register: UseFormRegister<ScheduleFormValues>
  errors: FieldErrors<ScheduleFormValues>['checklist']
}

/** Itens do checklist, na ordem em que o promotor os verá. Enter em um item abre o próximo. */
export function ChecklistFields({ control, register, errors }: ChecklistFieldsProps) {
  const { fields, insert, remove } = useFieldArray({ control, name: 'checklist' })
  const addButton = useRef<HTMLButtonElement>(null)
  const full = fields.length >= MAX_ITEMS

  return (
    <fieldset>
      <legend className="mb-1.5 font-medium">Checklist</legend>
      <ol className="grid gap-2">
        {fields.map((item, index) => (
          <li key={item.id} className="grid grid-cols-[1.5rem_1fr_auto] gap-x-2">
            <span aria-hidden="true" className="pt-3 text-ink-muted tabular-nums md:pt-2.5">
              {index + 1}.
            </span>
            <TextField
              label={`Item ${String(index + 1)}`}
              hideLabel
              maxLength={MAX_LENGTH}
              autoComplete="off"
              error={errors?.[index]?.text?.message}
              onKeyDown={(event) => {
                // isComposing: o Enter que confirma um acento ou uma sugestão do teclado não é um novo item
                if (event.key === 'Enter' && !event.nativeEvent.isComposing) {
                  event.preventDefault()
                  if (!full) insert(index + 1, { text: '' })
                }
              }}
              // eslint-disable-next-line @typescript-eslint/restrict-template-expressions -- o tipo do caminho exige o número
              {...register(`checklist.${index}.text`)}
            />
            <Button
              variant="secondary"
              aria-label={`Remover item ${String(index + 1)}`}
              onClick={() => {
                remove(index)
                addButton.current?.focus()
              }}
            >
              Remover
            </Button>
          </li>
        ))}
      </ol>
      <div className={fields.length > 0 ? 'mt-3' : undefined}>
        <Button
          ref={addButton}
          variant="secondary"
          aria-disabled={full}
          onClick={() => {
            if (!full) insert(fields.length, { text: '' })
          }}
        >
          Adicionar item
        </Button>
        <p className="mt-1.5 text-xs text-ink-muted">
          {full
            ? `Limite de ${String(MAX_ITEMS)} itens atingido.`
            : 'Opcional. Itens em branco são ignorados.'}
        </p>
      </div>
    </fieldset>
  )
}
