import { Suspense } from 'react'
import { NavLink, Outlet, ScrollRestoration } from 'react-router'
import { sectionsOf } from '@/app/access'
import type { Session } from '@/features/auth/session'
import { SessionWarning } from '@/features/auth/SessionWarning'
import { UserMenu } from '@/features/auth/UserMenu'
import { Brand } from '@/shared/ui/Brand'
import { Loading } from '@/shared/ui/Loading'

/** Moldura das telas: menu lateral no desktop; no celular, usuário no topo e menu em linha. */
export function AppLayout({ session }: { session: Session }) {
  return (
    <div className="min-h-dvh md:grid md:grid-cols-[14rem_1fr]">
      <a
        href="#conteudo"
        className="sr-only z-10 rounded-sm bg-brand px-3 py-2 font-medium text-white focus:not-sr-only focus:fixed focus:top-2 focus:left-2"
      >
        Ir para o conteúdo
      </a>

      <header className="grid grid-cols-[auto_1fr] border-b border-line bg-surface md:sticky md:top-0 md:flex md:h-dvh md:flex-col md:border-r md:border-b-0">
        <div className="px-4 pt-3 pb-2 md:px-5 md:pt-5 md:pb-6">
          <Brand />
        </div>
        <nav
          aria-label="Principal"
          className="order-last col-span-2 flex gap-1 overflow-x-auto px-2 md:order-none md:flex-1 md:flex-col md:px-3"
        >
          {sectionsOf(session.role).map(({ path, label }) => (
            <NavLink
              key={path}
              to={path}
              className="flex min-h-11 items-center border-b-2 border-transparent px-3 font-medium whitespace-nowrap text-ink-muted hover:text-ink aria-[current=page]:border-brand aria-[current=page]:text-brand md:min-h-9 md:border-b-0 md:border-l-2 md:hover:bg-canvas md:aria-[current=page]:bg-brand-soft"
            >
              {label}
            </NavLink>
          ))}
        </nav>
        <div className="min-w-0 self-center pr-2 md:self-auto md:border-t md:border-line md:py-3 md:pr-3 md:pl-5">
          <UserMenu session={session} />
        </div>
      </header>

      <main id="conteudo" tabIndex={-1} className="min-w-0 px-4 py-5 outline-none md:px-8 md:py-7">
        <SessionWarning key={session.token} session={session} />
        <Suspense fallback={<Loading />}>
          <Outlet />
        </Suspense>
      </main>
      <ScrollRestoration />
    </div>
  )
}
