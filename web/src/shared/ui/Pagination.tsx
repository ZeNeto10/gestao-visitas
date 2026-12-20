import { Link, type To } from 'react-router'

interface PaginationProps {
  /** A partir de 1. */
  page: number
  totalPages: number
  linkTo: (page: number) => To
  /** Depois do clique, para levar o foco ao novo conteúdo: o link usado pode deixar de existir. */
  onNavigate: () => void
}

export function Pagination({ page, totalPages, linkTo, onNavigate }: PaginationProps) {
  if (totalPages <= 1) {
    return null
  }
  const item = 'flex min-h-11 items-center px-1 font-medium md:min-h-9'
  const step = (label: string, target: number) =>
    target >= 1 && target <= totalPages ? (
      <Link
        to={linkTo(target)}
        onClick={onNavigate}
        className={`${item} text-brand underline-offset-4 hover:underline`}
      >
        {label}
      </Link>
    ) : (
      // O texto da página já diz que é a primeira ou a última
      <span aria-hidden="true" className={`${item} text-ink-muted`}>
        {label}
      </span>
    )

  return (
    <nav aria-label="Paginação" className="mt-3 flex items-center gap-5">
      {step('Anterior', page - 1)}
      <span>
        Página {page} de {totalPages}
      </span>
      {step('Próxima', page + 1)}
    </nav>
  )
}
