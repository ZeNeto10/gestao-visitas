import { useId, type ReactNode } from 'react'

/** Aparência comum dos campos. 16 px no celular: abaixo disso, o iPhone amplia a tela ao focar o campo. */
const controlClass =
  'h-11 w-full rounded-sm border border-field bg-surface text-base aria-invalid:border-danger md:h-10 md:text-sm'

export interface FieldProps {
  label: string
  /** Orientação de preenchimento, sempre visível. */
  hint?: string
  error?: string | undefined
  /** Só para leitores de tela, quando o visual já diz o que é o campo. */
  hideLabel?: boolean
}

interface ControlProps {
  id: string
  className: string
  'aria-invalid': boolean
  'aria-describedby': string | undefined
}

/** Liga o rótulo, a orientação e o erro ao campo, para quem usa leitor de tela. */
export function Field({
  label,
  hint,
  error,
  hideLabel = false,
  children,
}: FieldProps & { children: (control: ControlProps) => ReactNode }) {
  const id = useId()
  const hintId = `${id}-hint`
  const errorId = `${id}-error`
  const description = [error && errorId, hint && hintId].filter(Boolean).join(' ')

  return (
    <div>
      <label htmlFor={id} className={hideLabel ? 'sr-only' : 'mb-1.5 block font-medium'}>
        {label}
      </label>
      {children({
        id,
        className: controlClass,
        'aria-invalid': error !== undefined,
        'aria-describedby': description || undefined,
      })}
      {error && (
        <p id={errorId} className="mt-1.5 text-danger">
          {error}
        </p>
      )}
      {hint && (
        <p id={hintId} className="mt-1 text-xs text-ink-muted">
          {hint}
        </p>
      )}
    </div>
  )
}
