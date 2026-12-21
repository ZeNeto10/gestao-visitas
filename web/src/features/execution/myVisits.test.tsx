import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { VisitSummary } from '@/features/visits/useVisits'
import { pageOf } from '@/test/page'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs } from '@/test/session'
import { visit, visitDetail } from '@/test/visits'

const TODAY = '/api/v1/visits/me/today'
const WEEK = '/api/v1/visits/me/week'

/** Responde a uma das listas e guarda as páginas pedidas. */
function serve(path: string, visits: VisitSummary[], total = visits.length) {
  const pages: (string | null)[] = []
  server.use(
    http.get(path, ({ request }) => {
      pages.push(new URL(request.url).searchParams.get('page'))
      return pageOf(visits, total)
    }),
  )
  return pages
}

const cards = (name: string) =>
  within(screen.getByRole('list', { name }))
    .getAllByRole('listitem')
    .map((card) => card.textContent)

beforeEach(() => {
  signInAs('PROMOTER')
})

describe('my visits', () => {
  it('shows the visits of today, as cards', async () => {
    const pages = serve(TODAY, [
      visit({ notes: 'Levar o catálogo' }),
      visit({ status: 'IN_PROGRESS' }),
      visit({ status: 'COMPLETED', pendingItemsCount: 2, closedBySupervisor: true }),
      visit({ status: 'CANCELED' }),
    ])
    renderApp('/minhas-visitas')

    expect(await screen.findByText('4 visitas hoje')).toBeVisible()
    expect(cards('Visitas de hoje')).toEqual([
      'Mercado AuroraAvenida Paulista, 1578 · São Paulo/SPAgendadaLevar o catálogo',
      'Mercado AuroraAvenida Paulista, 1578 · São Paulo/SPEm andamento',
      'Mercado AuroraAvenida Paulista, 1578 · São Paulo/SPConcluída · encerrada pelo supervisor · 2 itens pendentes',
      'Mercado AuroraAvenida Paulista, 1578 · São Paulo/SPCancelada',
    ])
    expect(screen.getByRole('link', { name: 'Hoje' })).toHaveAttribute('aria-current', 'page')
    expect(pages).toEqual(['0'])
  })

  it.each([
    ['/minhas-visitas', 'Nenhuma visita para hoje.'],
    ['/minhas-visitas?periodo=semana', 'Nenhuma visita nesta semana.'],
  ])('tells when %s has none', async (path, message) => {
    serve(WEEK, [])
    renderApp(path)
    expect(await screen.findByText(message)).toBeVisible()
  })

  it('groups the week by day and marks today', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-22T15:00:00Z') })
    serve(WEEK, [
      visit({ scheduledDate: '2026-12-21', status: 'COMPLETED', pendingItemsCount: 0 }),
      visit({ scheduledDate: '2026-12-22' }),
      visit({ scheduledDate: '2026-12-22', status: 'MISSED' }),
    ])
    const { address } = renderApp('/minhas-visitas')
    await screen.findByText(/hoje|Nenhuma/)

    await userEvent.click(screen.getByRole('link', { name: 'Semana' }))

    expect(await screen.findByText('3 visitas nesta semana')).toBeVisible()
    expect(address()).toBe('/minhas-visitas?periodo=semana')
    expect(screen.getAllByRole('heading', { level: 2 }).map((day) => day.textContent)).toEqual([
      'seg., 21/12/2026',
      'ter., 22/12/2026 · hoje',
    ])
    expect(cards('Visitas de ter., 22/12/2026 · hoje')).toHaveLength(2)
    expect(screen.getByRole('link', { name: 'Semana' })).toHaveAttribute('aria-current', 'page')
    vi.useRealTimers()
  })

  it('keeps the period when changing the page', async () => {
    const pages = serve(WEEK, [visit()], 21)
    const { address } = renderApp('/minhas-visitas?periodo=semana')

    await userEvent.click(await screen.findByRole('link', { name: 'Próxima' }))

    await waitFor(() => {
      expect(pages.at(-1)).toBe('1')
    })
    expect(address()).toBe('/minhas-visitas?periodo=semana&pagina=2')
  })

  it('explains a failure and tries again', async () => {
    let failing = true
    server.use(
      http.get(TODAY, () =>
        failing ? problem(403, 'access-denied', 'Seu usuário não está mais ativo.') : pageOf([]),
      ),
    )
    renderApp('/minhas-visitas')
    expect(await screen.findByRole('alert')).toHaveTextContent('Seu usuário não está mais ativo.')

    failing = false
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByText('Nenhuma visita para hoje.')).toBeVisible()
  })
})

describe('my visit', () => {
  const checkIn = {
    at: '2026-12-21T13:05:00Z',
    latitude: 0,
    longitude: 0,
    accuracy: null,
    distanceMeters: 20,
    radiusMeters: 100,
  }
  const items = [
    { id: 'a', description: 'Fotografar', done: true },
    { id: 'b', description: 'Repor', done: false },
  ]

  it('opens from its card and comes back to the same period', async () => {
    serve(WEEK, [visit({ id: 'visita' })])
    server.use(
      http.get('/api/v1/visits/:id', () =>
        HttpResponse.json(visitDetail({ notes: 'Linha 1\nLinha 2', checklist: items })),
      ),
    )
    const { address } = renderApp('/minhas-visitas?periodo=semana')

    await userEvent.click(await screen.findByRole('link', { name: 'Mercado Aurora' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Mercado Aurora' })).toBeVisible()
    expect(address()).toBe('/minhas-visitas/visita')
    const data = within(screen.getByRole('region', { name: 'Dados' }))
    expect(data.getByText('seg., 21/12/2026')).toBeVisible()
    expect(data.getByText(/Linha 1/)).toHaveTextContent('Linha 1 Linha 2')
    expect(data.queryByText('Check-in')).not.toBeInTheDocument()
    expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'Fotografar',
      'Repor',
    ])

    await userEvent.click(screen.getByRole('link', { name: 'Voltar às minhas visitas' }))
    expect(address()).toBe('/minhas-visitas?periodo=semana')
  })

  it('shows how it went', async () => {
    const checkOut = { at: '2026-12-21T14:20:00Z', latitude: null, longitude: null, accuracy: null }
    server.use(
      http.get('/api/v1/visits/:id', () =>
        HttpResponse.json(
          visitDetail({
            status: 'COMPLETED',
            checkIn,
            checkOut,
            checklist: items,
            pendingItemsCount: 1,
          }),
        ),
      ),
    )
    renderApp('/minhas-visitas/visita')

    const data = within(await screen.findByRole('region', { name: 'Dados' }))
    expect(data.getByText('21/12/2026, 10:05')).toBeVisible()
    expect(data.getByText('21/12/2026, 11:20')).toBeVisible()
    expect(screen.getByText('Concluída com 1 item pendente.')).toBeVisible()
  })

  it.each([
    [
      visitDetail({ status: 'CANCELED', statusReason: 'Loja em reforma' }),
      ['Motivo', 'Loja em reforma'],
    ],
    [
      visitDetail({
        status: 'COMPLETED',
        checkIn,
        closedBySupervisor: true,
        closure: { at: '2026-12-22T11:00:00Z', by: { id: '2', name: 'Bruno Barbosa' } },
        pendingItemsCount: 0,
      }),
      ['Encerramento', 'Pelo supervisor, em 22/12/2026, 08:00'],
    ],
  ])('explains how a visit ended (%#)', async (detail, [name, value]) => {
    server.use(http.get('/api/v1/visits/:id', () => HttpResponse.json(detail)))
    renderApp('/minhas-visitas/visita')

    const data = within(await screen.findByRole('region', { name: 'Dados' }))
    expect(data.getByText(name ?? '')).toBeVisible()
    expect(data.getByText(value ?? '')).toBeVisible()
  })

  it('tries again after a failure', async () => {
    let failing = true
    server.use(
      http.get('/api/v1/visits/:id', () =>
        failing
          ? problem(403, 'access-denied', 'Seu usuário não está mais ativo.')
          : HttpResponse.json(visitDetail()),
      ),
    )
    renderApp('/minhas-visitas/visita')
    expect(await screen.findByRole('alert')).toBeVisible()

    failing = false
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Mercado Aurora' })).toBeVisible()
  })

  it('tells when the visit is not found, as for one of another promoter', async () => {
    server.use(
      http.get('/api/v1/visits/:id', () =>
        problem(404, 'resource-not-found', 'Visita não encontrada.'),
      ),
    )
    renderApp('/minhas-visitas/outra')

    expect(await screen.findByRole('alert')).toHaveTextContent('Visita não encontrada.')
    expect(screen.getByRole('link', { name: 'Voltar às minhas visitas' })).toHaveAttribute(
      'href',
      '/minhas-visitas',
    )
  })
})
