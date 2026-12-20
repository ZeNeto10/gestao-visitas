import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll } from 'vitest'
import { restoreSession } from '@/features/auth/session'
import { sessionMiddleware } from '@/features/auth/sessionMiddleware'
import { api } from '@/shared/api/client'
import { server } from '@/test/server'

beforeAll(() => {
  api.use(sessionMiddleware)
  server.listen({ onUnhandledFrame: 'error' })
})

afterEach(() => {
  cleanup()
  server.resetHandlers()
  sessionStorage.clear()
  restoreSession()
})

afterAll(() => {
  server.close()
})
