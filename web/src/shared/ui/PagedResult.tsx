import type { UseQueryResult } from '@tanstack/react-query'
import { useRef, type ReactNode } from 'react'
import { Link, type To } from 'react-router'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'
import { Pagination } from '@/shared/ui/Pagination'

interface Page<T> {
  content: T[]
  page: { totalElements: number; totalPages: number }
}

interface PagedResultProps<T> {
  query: UseQueryResult<Page<T>>
  /** A partir de 1. */
  page: number
  linkTo: (page: number) => To
  loading: string
  describe: (total: number) => string
  /** Mostra os itens da página; só é chamado quando há algum. */
  children: (items: T[]) => ReactNode
}

/** Resultado de uma lista paginada: espera, falha, resumo, itens e páginas. */
export function PagedResult<T>({
  query,
  page,
  linkTo,
  loading,
  describe,
  children,
}: PagedResultProps<T>) {
  const { data, error, isPending, isFetching, isPlaceholderData, refetch } = query
  const summary = useRef<HTMLParagraphElement>(null)
  // Endereço antigo ou editado: há itens, mas menos páginas do que a pedida
  const pastTheEnd = data !== undefined && data.page.totalElements > 0 && data.content.length === 0

  const focusSummary = () => {
    summary.current?.focus({ preventScroll: true })
  }

  return (
    <>
      {error && (
        <LoadError
          error={error}
          retrying={isFetching}
          onRetry={() => {
            void refetch()
          }}
        />
      )}
      {isPending && <Loading>{loading}</Loading>}

      {data && (
        <section aria-label="Resultado" aria-busy={isPlaceholderData}>
          <p ref={summary} role="status" tabIndex={-1} className="mb-2 outline-none">
            {isPlaceholderData ? 'Atualizando a lista…' : describe(data.page.totalElements)}
          </p>
          {pastTheEnd && (
            <p>
              Esta página não existe.{' '}
              <Link
                to={linkTo(data.page.totalPages)}
                onClick={focusSummary}
                className="font-medium text-brand underline underline-offset-4"
              >
                Ir para a última
              </Link>
            </p>
          )}
          <div className={isPlaceholderData ? 'opacity-60' : undefined}>
            {data.content.length > 0 && children(data.content)}
            {!pastTheEnd && (
              <Pagination
                page={page}
                totalPages={data.page.totalPages}
                linkTo={linkTo}
                onNavigate={focusSummary}
              />
            )}
          </div>
        </section>
      )}
    </>
  )
}
