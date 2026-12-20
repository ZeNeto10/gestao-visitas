import { BackToHome } from '@/app/BackToHome'
import { PageHeader } from '@/shared/ui/PageHeader'

export function NotFoundPage() {
  return (
    <>
      <PageHeader
        title="Página não encontrada"
        description="O endereço pode ter sido digitado errado ou a página mudou de lugar."
      />
      <BackToHome />
    </>
  )
}
