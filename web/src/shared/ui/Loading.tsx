/** Espera por um conteúdo que ainda não apareceu. */
export function Loading({ children = 'Carregando…' }: { children?: string }) {
  return (
    <p role="status" className="py-6 text-ink-muted">
      {children}
    </p>
  )
}
