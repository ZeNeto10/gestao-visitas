import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { pageOf } from '@/test/page'
import { checkInSettings } from '@/test/stores'

/** API simulada: cada teste define as respostas de que precisa. As configurações e as listas de visitas vazias já vêm respondidas. */
export const server = setupServer(
  http.get('/api/v1/settings/check-in', () => HttpResponse.json(checkInSettings)),
  // Telas iniciais do SUPERVISOR e do PROMOTER
  http.get('/api/v1/visits', () => pageOf([])),
  http.get('/api/v1/visits/me/today', () => pageOf([])),
)
