import { setupServer } from 'msw/node'

/** API simulada: cada teste define as respostas de que precisa. */
export const server = setupServer()
