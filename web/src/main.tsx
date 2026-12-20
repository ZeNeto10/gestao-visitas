import { QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter } from 'react-router'
import { RouterProvider } from 'react-router/dom'
import '@/app/index.css'
import { createQueryClient } from '@/app/queryClient'
import { routes } from '@/app/routes'
import { restoreSession } from '@/features/auth/session'
import { sessionMiddleware } from '@/features/auth/sessionMiddleware'
import { api } from '@/shared/api/client'

const root = document.getElementById('root')
if (!root) {
  throw new Error('Elemento #root não encontrado no index.html')
}

api.use(sessionMiddleware)
restoreSession()

createRoot(root).render(
  <StrictMode>
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={createBrowserRouter(routes)} />
    </QueryClientProvider>
  </StrictMode>,
)
