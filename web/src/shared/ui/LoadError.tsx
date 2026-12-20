import { ApiError } from '@/shared/api/errors'
import { Alert } from '@/shared/ui/Alert'
import { Button } from '@/shared/ui/Button'

interface LoadErrorProps {
  error: Error
  retrying: boolean
  onRetry: () => void
}

/**
 * Falha ao buscar dados, com a opção de tentar de novo sem recarregar a página. Insistir não adianta se a API recusou o
 * pedido, como em um item que não existe.
 */
export function LoadError({ error, retrying, onRetry }: LoadErrorProps) {
  if (error instanceof ApiError && error.kind === 'rejected') {
    return <Alert tone="danger">{error.message}</Alert>
  }
  return (
    <div className="mb-6">
      <Alert tone="danger">{error.message}</Alert>
      <Button pending={retrying} onClick={onRetry}>
        {retrying ? 'Tentando…' : 'Tentar de novo'}
      </Button>
    </div>
  )
}
