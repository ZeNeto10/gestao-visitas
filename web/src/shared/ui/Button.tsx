import type { ComponentProps } from 'react'
import { buttonClass, type ButtonVariant } from '@/shared/ui/buttonStyles'

interface ButtonProps extends ComponentProps<'button'> {
  /** Ação em andamento: novos cliques são ignorados, sem tirar o foco do botão. */
  pending?: boolean
  variant?: ButtonVariant
}

export function Button({ pending = false, variant, onClick, ...props }: ButtonProps) {
  return (
    <button
      type="button"
      aria-disabled={pending}
      {...props}
      onClick={(event) => {
        if (pending) {
          event.preventDefault()
          return
        }
        onClick?.(event)
      }}
      className={buttonClass(variant)}
    />
  )
}
