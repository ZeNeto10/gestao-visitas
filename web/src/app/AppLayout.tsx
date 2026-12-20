import { NavLink, Outlet } from 'react-router'
import { Brand } from '@/shared/ui/Brand'

/** Moldura das telas: barra lateral no desktop, e topo com o menu em linha no celular. */
export function AppLayout() {
  return (
    <div className="min-h-dvh md:grid md:grid-cols-[14rem_1fr]">
      <a
        href="#conteudo"
        className="sr-only z-10 rounded-sm bg-brand px-3 py-2 font-medium text-white focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        Ir para o conteúdo
      </a>

      <header className="border-b border-line bg-surface md:sticky md:top-0 md:h-dvh md:border-r md:border-b-0">
        <div className="px-4 pt-4 pb-3 md:px-5 md:pt-5 md:pb-6">
          <Brand />
        </div>
        <nav aria-label="Principal" className="flex gap-1 overflow-x-auto px-2 md:flex-col md:px-3">
          <NavLink
            to="/"
            end
            className="flex min-h-11 items-center border-b-2 border-transparent px-3 font-medium text-ink-muted hover:text-ink aria-[current=page]:border-brand aria-[current=page]:text-brand md:min-h-9 md:border-b-0 md:border-l-2 md:hover:bg-canvas md:aria-[current=page]:bg-brand-soft"
          >
            Início
          </NavLink>
        </nav>
      </header>

      <main id="conteudo" tabIndex={-1} className="min-w-0 px-4 py-5 outline-none md:px-8 md:py-7">
        <Outlet />
      </main>
    </div>
  )
}
