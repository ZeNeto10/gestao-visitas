import { Suspense, type ComponentType } from 'react'
import type { RouteObject } from 'react-router'
import { sections } from '@/app/access'
import { AppLayout } from '@/app/AppLayout'
import { ComingSoonPage } from '@/app/ComingSoonPage'
import { ErrorPage } from '@/app/ErrorPage'
import { GuestOnly, HomeRedirect, RequireRole, RequireSession } from '@/app/guards'
import {
  CreateStorePage,
  EditStorePage,
  LoginPage,
  MyVisitPage,
  MyVisitsPage,
  ScheduleVisitPage,
  StoresPage,
  VisitDetailPage,
  VisitsPage,
} from '@/app/lazyPages'
import { NotFoundPage } from '@/app/NotFoundPage'

/** Telas já prontas. As outras mostram que estão em construção. */
const pages: Partial<Record<string, ComponentType>> = {
  '/lojas': StoresPage,
  '/visitas': VisitsPage,
  '/minhas-visitas': MyVisitsPage,
}

export const routes: RouteObject[] = [
  {
    path: '/entrar',
    errorElement: <ErrorPage />,
    element: (
      <GuestOnly>
        <Suspense>
          <LoginPage />
        </Suspense>
      </GuestOnly>
    ),
  },
  {
    errorElement: <ErrorPage />,
    element: <RequireSession>{(session) => <AppLayout session={session} />}</RequireSession>,
    children: [
      { index: true, element: <HomeRedirect /> },
      ...sections.map((section) => {
        const Page = pages[section.path]
        return {
          path: section.path,
          element: (
            <RequireRole roles={section.roles}>
              {Page ? <Page /> : <ComingSoonPage title={section.label} />}
            </RequireRole>
          ),
        }
      }),
      {
        path: '/minhas-visitas/:id',
        element: (
          <RequireRole roles={['PROMOTER']}>
            <MyVisitPage />
          </RequireRole>
        ),
      },
      {
        path: '/visitas/nova',
        element: (
          <RequireRole roles={['SUPERVISOR']}>
            <ScheduleVisitPage />
          </RequireRole>
        ),
      },
      {
        path: '/visitas/:id',
        element: (
          <RequireRole roles={['SUPERVISOR', 'ADMIN']}>
            <VisitDetailPage />
          </RequireRole>
        ),
      },
      {
        path: '/lojas/nova',
        element: (
          <RequireRole roles={['SUPERVISOR']}>
            <CreateStorePage />
          </RequireRole>
        ),
      },
      {
        path: '/lojas/:id',
        element: (
          <RequireRole roles={['SUPERVISOR']}>
            <EditStorePage />
          </RequireRole>
        ),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
