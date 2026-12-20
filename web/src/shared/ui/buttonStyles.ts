export type ButtonVariant = 'primary' | 'secondary' | 'danger'

const variants: Record<ButtonVariant, string> = {
  primary: 'border-brand bg-brand text-white hover:bg-brand-strong',
  secondary: 'border-field bg-surface text-ink hover:border-ink',
  danger: 'border-danger bg-danger text-white hover:brightness-90',
}

/** Aparência de botão, também para links que levam a uma ação. */
export function buttonClass(variant: ButtonVariant = 'primary'): string {
  return `inline-flex min-h-11 cursor-pointer items-center justify-center rounded-sm border px-4 font-medium whitespace-nowrap aria-disabled:cursor-progress aria-disabled:opacity-80 md:min-h-10 ${variants[variant]}`
}
