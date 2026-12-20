import type { ComponentProps } from 'react'
import { Field, type FieldProps } from '@/shared/ui/Field'

export function TextField({
  label,
  hint,
  error,
  hideLabel = false,
  ...props
}: FieldProps & Omit<ComponentProps<'input'>, keyof FieldProps>) {
  return (
    <Field label={label} hint={hint} error={error} hideLabel={hideLabel}>
      {(control) => <input {...props} {...control} className={`${control.className} px-3`} />}
    </Field>
  )
}
