interface PageHeaderProps {
  title: string
  description?: string
}

/** Título da tela, também usado na aba do navegador. */
export function PageHeader({ title, description }: PageHeaderProps) {
  return (
    <header className="mb-5 border-b border-line pb-4">
      <title>{`${title} · Gestão de Visitas`}</title>
      <h1 className="text-xl font-semibold tracking-tight">{title}</h1>
      {description && <p className="mt-1 max-w-prose text-ink-muted">{description}</p>}
    </header>
  )
}
