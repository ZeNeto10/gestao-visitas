import type { ComponentProps } from 'react'

interface ButtonProps extends ComponentProps<'button'> {
  /** Ação em andamento: novos cliques são ignorados, sem tirar o foco do botão. */
  pending?: boolean
}

export function Button({ pending = false, onClick, ...props }: ButtonProps) {
  return (
    <button
      type="button"
      {...props}
      aria-disabled={pending}
      onClick={(event) => {
        if (pending) {
          event.preventDefault()
          return
        }
        onClick?.(event)
      }}
      className="min-h-11 cursor-pointer rounded-sm bg-brand px-4 font-medium text-white hover:bg-brand-strong aria-disabled:cursor-progress aria-disabled:opacity-80 md:min-h-10"
    />
  )
}
