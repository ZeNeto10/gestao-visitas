import { BackToHome } from '@/app/BackToHome'
import { PageHeader } from '@/shared/ui/PageHeader'

export function AccessDeniedPage() {
  return (
    <>
      <PageHeader
        title="Acesso negado"
        description="Seu perfil não tem permissão para abrir esta página."
      />
      <BackToHome />
    </>
  )
}
