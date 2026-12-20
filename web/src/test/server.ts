import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { pageOf } from '@/test/page'
import { checkInSettings } from '@/test/stores'

/** API simulada: cada teste define as respostas de que precisa. As configurações e uma lista de visitas vazia já vêm respondidas. */
export const server = setupServer(
  http.get('/api/v1/settings/check-in', () => HttpResponse.json(checkInSettings)),
  // Tela inicial do SUPERVISOR
  http.get('/api/v1/visits', () => pageOf([])),
)
