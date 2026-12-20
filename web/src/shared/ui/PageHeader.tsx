import type { ReactNode } from 'react'

interface PageHeaderProps {
  title: string
  description?: string
  /** Ação principal da tela, ao lado do título. */
  action?: ReactNode
}

/** Título da tela, também usado na aba do navegador. */
export function PageHeader({ title, description, action }: PageHeaderProps) {
  return (
    <header className="mb-5 flex flex-wrap items-center justify-between gap-x-6 gap-y-3 border-b border-line pb-4">
      <title>{`${title} · Gestão de Visitas`}</title>
      <div className="min-w-0">
        <h1 className="text-xl font-semibold tracking-tight wrap-anywhere">{title}</h1>
        {description && <p className="mt-1 max-w-prose text-ink-muted">{description}</p>}
      </div>
      {action}
    </header>
  )
}
