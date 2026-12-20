import type { ComponentProps } from 'react'
import { Field } from '@/shared/ui/Field'

interface SelectFieldProps extends ComponentProps<'select'> {
  label: string
  options: readonly { value: string; label: string }[]
}

export function SelectField({ label, options, ...props }: SelectFieldProps) {
  return (
    <Field label={label}>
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
