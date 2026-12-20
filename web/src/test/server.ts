import { http, HttpResponse } from 'msw'
import { setupServer } from 'msw/node'
import { checkInSettings } from '@/test/stores'

/** API simulada: cada teste define as respostas de que precisa. As configurações já vêm respondidas. */
export const server = setupServer(
  http.get('/api/v1/settings/check-in', () => HttpResponse.json(checkInSettings)),
)
