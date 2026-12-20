import { Brand } from '@/shared/ui/Brand'
import { Button } from '@/shared/ui/Button'
import { PageHeader } from '@/shared/ui/PageHeader'

/** Última proteção contra um erro inesperado: sem ela, o React Router mostra uma tela técnica em inglês. */
export function ErrorPage() {
  return (
    <main className="mx-auto max-w-lg px-4 py-10">
      <div className="mb-8">
        <Brand />
      </div>
      <PageHeader
        title="Algo deu errado"
        description="Não foi possível mostrar esta tela. Recarregue a página para tentar de novo."
      />
      <Button
        onClick={() => {
          window.location.reload()
        }}
      >
        Recarregar
      </Button>
    </main>
  )
}
