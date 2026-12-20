import type { ComponentProps } from 'react'
import { Field, type FieldProps } from '@/shared/ui/Field'

export function TextAreaField({
  label,
  hint,
  error,
  ...props
}: FieldProps & Omit<ComponentProps<'textarea'>, keyof FieldProps>) {
  return (
    <Field label={label} hint={hint} error={error}>
      {(control) => (
        <textarea
          rows={4}
          {...props}
          {...control}
          className={`${control.className} block h-auto! px-3 py-2`}
        />
      )}
    </Field>
  )
}
