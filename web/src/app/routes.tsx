import type { RouteObject } from 'react-router'
import { sections } from '@/app/access'
import { AppLayout } from '@/app/AppLayout'
import { ComingSoonPage } from '@/app/ComingSoonPage'
import { ErrorPage } from '@/app/ErrorPage'
import { GuestOnly, HomeRedirect, RequireRole, RequireSession } from '@/app/guards'
import { NotFoundPage } from '@/app/NotFoundPage'
import { LoginPage } from '@/features/auth/LoginPage'

export const routes: RouteObject[] = [
  {
    path: '/entrar',
    errorElement: <ErrorPage />,
    element: (
      <GuestOnly>
        <LoginPage />
      </GuestOnly>
    ),
  },
  {
    errorElement: <ErrorPage />,
    element: <RequireSession>{(session) => <AppLayout session={session} />}</RequireSession>,
    children: [
      { index: true, element: <HomeRedirect /> },
      ...sections.map((section) => ({
        path: section.path,
        element: (
          <RequireRole section={section}>
            <ComingSoonPage title={section.label} />
          </RequireRole>
        ),
      })),
      { path: '*', element: <NotFoundPage /> },
    ],
  },
]
