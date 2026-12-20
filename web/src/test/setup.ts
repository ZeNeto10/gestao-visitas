import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterAll, afterEach, beforeAll } from 'vitest'
import { restoreSession } from '@/features/auth/session'
import { sessionMiddleware } from '@/features/auth/sessionMiddleware'
import { api } from '@/shared/api/client'
import { server } from '@/test/server'

beforeAll(() => {
  // O que falta no jsdom: rolar a página e até um elemento, abrir um dialog e, para o Leaflet desenhar o círculo, o SVG
  window.scrollTo = () => undefined
  Element.prototype.scrollIntoView = () => undefined
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true
  }
  HTMLDialogElement.prototype.close = function () {
    this.open = false
  }
  Object.defineProperty(SVGSVGElement.prototype, 'createSVGRect', { value: () => undefined })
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
