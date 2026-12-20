import type { ComponentProps } from 'react'
import { Field } from '@/shared/ui/Field'

interface SelectFieldProps extends ComponentProps<'select'> {
  label: string
  error?: string | undefined
  options: readonly { value: string; label: string }[]
}

export function SelectField({ label, error, options, ...props }: SelectFieldProps) {
  return (
    <Field label={label} error={error}>
      {(control) => (
        // O navegador já recua o texto do seletor alguns pixels
        <select {...props} {...control} className={`${control.className} px-2`}>
          {options.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      )}
    </Field>
  )
}
