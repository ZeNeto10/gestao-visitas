import { useId, type ComponentProps } from 'react'

interface TextFieldProps extends ComponentProps<'input'> {
  label: string
  error: string | undefined
}

export function TextField({ label, error, ...props }: TextFieldProps) {
  const id = useId()
  const errorId = `${id}-error`

  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block font-medium">
        {label}
      </label>
      <input
        id={id}
        {...props}
        aria-invalid={error !== undefined}
        aria-describedby={error ? errorId : undefined}
        // 16 px no celular: abaixo disso, o iPhone amplia a tela ao focar o campo
        className="h-11 w-full rounded-sm border border-field bg-surface px-3 text-base aria-invalid:border-danger md:h-10 md:text-sm"
      />
      {error && (
        <p id={errorId} className="mt-1.5 text-danger">
          {error}
        </p>
      )}
    </div>
  )
}
