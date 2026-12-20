import { Link } from 'react-router'
import { PageHeader } from '@/shared/ui/PageHeader'

export function NotFoundPage() {
  return (
    <>
      <PageHeader
        title="Página não encontrada"
        description="O endereço pode ter sido digitado errado ou a página mudou de lugar."
      />
      <Link
        to="/"
        className="font-medium text-brand underline underline-offset-4 hover:text-brand-strong"
      >
        Voltar ao início
      </Link>
    </>
  )
}
