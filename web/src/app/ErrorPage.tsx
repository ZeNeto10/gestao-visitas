import { Brand } from '@/shared/ui/Brand'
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
      <button
        type="button"
        onClick={() => {
          window.location.reload()
        }}
        className="min-h-11 cursor-pointer rounded-sm bg-brand px-4 font-medium text-white hover:bg-brand-strong md:min-h-9"
      >
        Recarregar
      </button>
    </main>
  )
}
