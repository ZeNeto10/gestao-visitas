import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import type { VisitSummary } from '@/features/visits/useVisits'
import { pageOf } from '@/test/page'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs } from '@/test/session'
import { CLOSED, MARIA, MERCADO, PEDRO, visit, visitDetail } from '@/test/visits'

/** Responde às visitas e guarda os filtros recebidos. */
function serveVisits(visits: VisitSummary[], total = visits.length) {
  const queries: Record<string, string>[] = []
  server.use(
    http.get('/api/v1/visits', ({ request }) => {
      queries.push(Object.fromEntries(new URL(request.url).searchParams))
      return pageOf(visits, total)
    }),
  )
  return queries
}

/** Responde às buscas de promotor e de loja e guarda o que foi pedido. */
function serveOptions() {
  const queries: string[] = []
  server.use(
    http.get('/api/v1/promoters', ({ request }) => {
      const query = new URL(request.url).searchParams
      queries.push(query.toString())
      const found = query.get('active') === 'true' ? [MARIA, { id: '9', name: 'Zélia' }] : [PEDRO]
      return pageOf(found)
    }),
    http.get('/api/v1/stores', ({ request }) => {
      const query = new URL(request.url).searchParams
      queries.push(query.toString())
      return query.get('active') === 'true' ? pageOf([MERCADO], 25) : pageOf([CLOSED])
    }),
  )
  return queries
}

const summary = () => within(screen.getByRole('region', { name: 'Resultado' })).getByRole('status')
const filter = () => userEvent.click(screen.getByRole('button', { name: 'Filtrar' }))
/** Opções da lista aberta, sem as do seletor de situação. */
const findOptions = async () => within(await screen.findByRole('listbox')).findAllByRole('option')
const promoterField = () => screen.findByRole('combobox', { name: 'Promotor' })
const storeField = () => screen.findByRole('combobox', { name: 'Loja' })

beforeEach(() => {
  signInAs('SUPERVISOR')
})

describe('visit list', () => {
  it('shows each visit and how it ended', async () => {
    const queries = serveVisits([
      visit(),
      visit({ status: 'IN_PROGRESS' }),
      visit({ status: 'COMPLETED', pendingItemsCount: 0 }),
      visit({ status: 'COMPLETED', pendingItemsCount: 1 }),
      visit({ status: 'COMPLETED', pendingItemsCount: 2, closedBySupervisor: true }),
      visit({ status: 'MISSED' }),
      visit({ status: 'CANCELED' }),
    ])
    renderApp('/visitas')

    const table = await screen.findByRole('table', { name: 'Visitas' })
    const rows = within(table).getAllByRole('row').slice(1)
    expect(rows[0]).toHaveTextContent(/seg., 21\/12\/2026.*Mercado AuroraSão Paulo\/SPMaria Souza/)
    expect(rows.map((row) => within(row).getAllByRole('cell').at(-1)?.textContent)).toEqual([
      'Agendada',
      'Em andamento',
      'Concluída',
      'Concluída1 item pendente',
      'Concluída2 itens pendentesEncerrada pelo supervisor',
      'Não realizada',
      'Cancelada',
    ])
    expect(summary()).toHaveTextContent('7 visitas')
    expect(queries).toEqual([{ page: '0' }])
  })

  it('opens the visit from its row and comes back to the same list', async () => {
    const opened = visit({ id: 'visita' })
    serveVisits([opened])
    server.use(
      http.get('/api/v1/visits/:id', () => HttpResponse.json(visitDetail())),
      http.get('/api/v1/stores/:id', () => HttpResponse.json(MERCADO)),
    )
    const { address } = renderApp('/visitas?situacao=agendada')

    await userEvent.click(
      await screen.findByRole('link', { name: 'Mercado Aurora, seg., 21/12/2026, Maria Souza' }),
    )

    expect(await screen.findByRole('heading', { name: 'Visita: Mercado Aurora' })).toBeVisible()
    expect(address()).toBe('/visitas/visita')
    await userEvent.click(screen.getByRole('link', { name: 'Voltar às visitas' }))
    expect(address()).toBe('/visitas?situacao=agendada')
  })

  it('is also open to the ADMIN', async () => {
    signInAs('ADMIN')
    serveVisits([visit()])
    renderApp('/visitas')

    expect(await screen.findByText('1 visita')).toBeVisible()
  })

  it('tells when there is none', async () => {
    renderApp('/visitas')
    expect(await screen.findByText('Nenhuma visita cadastrada.')).toBeVisible()
  })

  it('keeps the filters when changing the page', async () => {
    const queries = serveVisits([visit()], 21)
    const { address } = renderApp('/visitas?situacao=agendada')

    await userEvent.click(await screen.findByRole('link', { name: 'Próxima' }))

    await waitFor(() => {
      expect(queries.at(-1)).toEqual({ status: 'SCHEDULED', page: '1' })
    })
    expect(address()).toBe('/visitas?situacao=agendada&pagina=2')
  })
})

describe('visit filters', () => {
  it('go to the address and to the API, and can be cleared', async () => {
    const queries = serveVisits([])
    serveOptions()
    const { address } = renderApp('/visitas?pagina=3')

    fireEvent.change(await screen.findByLabelText('De'), { target: { value: '2026-12-01' } })
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-12-31' } })
    await userEvent.type(await promoterField(), 'maria')
    await userEvent.click(await screen.findByRole('option', { name: 'Maria Souza' }))
    await userEvent.click(await storeField())
    await userEvent.click(await screen.findByRole('option', { name: /Mercado Aurora/ }))
    await userEvent.selectOptions(screen.getByLabelText('Situação'), 'Em andamento')
    await filter()

    expect(await screen.findByText('Nenhuma visita encontrada com esses filtros.')).toBeVisible()
    expect(address()).toBe(
      `/visitas?de=2026-12-01&ate=2026-12-31&promotor=${MARIA.id}&loja=${MERCADO.id}&situacao=em-andamento`,
    )
    expect(queries.at(-1)).toEqual({
      from: '2026-12-01',
      to: '2026-12-31',
      promoterId: MARIA.id,
      storeId: MERCADO.id,
      status: 'IN_PROGRESS',
      page: '0',
    })
    // Sem visitas na lista, os nomes são os da escolha
    expect(await promoterField()).toHaveValue('Maria Souza')
    expect(await storeField()).toHaveValue('Mercado Aurora')

    await userEvent.click(screen.getByRole('link', { name: 'Limpar' }))
    expect(address()).toBe('/visitas')
    expect(await promoterField()).toHaveValue('')
    expect(screen.getByLabelText('De')).toHaveValue('')
  })

  it('refuse an end before the start', async () => {
    const queries = serveVisits([])
    renderApp('/visitas')
    fireEvent.change(await screen.findByLabelText('De'), { target: { value: '2026-12-10' } })
    fireEvent.change(screen.getByLabelText('Até'), { target: { value: '2026-12-09' } })
    await filter()

    expect(await screen.findByText('A data final não pode ser anterior à inicial.')).toBeVisible()
    expect(queries).toHaveLength(1)
  })

  it('warn about a text that was not chosen from the list', async () => {
    const queries = serveVisits([])
    serveOptions()
    renderApp('/visitas')
    await userEvent.type(await promoterField(), 'mar')
    await userEvent.type(await storeField(), 'mer')
    await screen.findByRole('listbox')
    await userEvent.keyboard('{Enter}')

    expect(await screen.findByText('Escolha um promotor da lista.')).toBeVisible()
    expect(screen.getByText('Escolha uma loja da lista.')).toBeVisible()
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
    expect(await promoterField()).toHaveFocus()
    expect(queries).toHaveLength(1)

    await userEvent.clear(await promoterField())
    await userEvent.clear(await storeField())
    expect(screen.queryByText('Escolha um promotor da lista.')).not.toBeInTheDocument()
  })
})

describe('names of the filters in the address', () => {
  it('come from the visits', async () => {
    serveVisits([visit()])
    renderApp(`/visitas?promotor=${MARIA.id}&loja=${MERCADO.id}`)

    await screen.findByText('1 visita')
    expect(await promoterField()).toHaveValue('Maria Souza')
    expect(await storeField()).toHaveValue('Mercado Aurora')
  })

  it('come from the API when there are no visits', async () => {
    serveVisits([])
    server.use(
      http.get('/api/v1/promoters/:id', async () => {
        await delay(30)
        return HttpResponse.json({ ...PEDRO, active: false })
      }),
      http.get('/api/v1/stores/:id', () => HttpResponse.json({ ...MERCADO, active: false })),
    )
    renderApp(`/visitas?promotor=${PEDRO.id}&loja=${MERCADO.id}`)

    await waitFor(async () => {
      expect(await storeField()).toHaveValue('Mercado Aurora')
    })
    expect(await promoterField()).toHaveValue('Carregando…')
    await waitFor(async () => {
      expect(await promoterField()).toHaveValue('Pedro Antigo')
    })
  })

  it('are generic when the API does not know them', async () => {
    serveVisits([])
    server.use(
      http.get('/api/v1/promoters/:id', () =>
        problem(404, 'resource-not-found', 'Promotor não encontrado.'),
      ),
      http.get('/api/v1/stores/:id', () =>
        problem(404, 'resource-not-found', 'Loja não encontrada.'),
      ),
    )
    renderApp(`/visitas?promotor=${MARIA.id}&loja=${MERCADO.id}`)

    await waitFor(async () => {
      expect(await promoterField()).toHaveValue('Promotor do filtro')
    })
    expect(await storeField()).toHaveValue('Loja do filtro')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('search in the filters', () => {
  it('works with the keyboard', async () => {
    serveOptions()
    const { address } = renderApp('/visitas')
    const field = await promoterField()
    expect(field).toHaveAttribute('aria-expanded', 'false')
    field.focus()

    await userEvent.keyboard('{ArrowDown}')
    const [maria, zelia] = await findOptions()
    expect(field).toHaveAttribute('aria-expanded', 'true')
    await userEvent.keyboard('{ArrowUp}')
    expect(field).toHaveAttribute('aria-activedescendant', zelia?.id)
    await userEvent.keyboard('{ArrowDown}')
    expect(field).toHaveAttribute('aria-activedescendant', maria?.id)

    await userEvent.keyboard('{Escape}')
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
    expect(field).toHaveFocus()

    await userEvent.keyboard('{ArrowDown}{ArrowDown}{Enter}')
    expect(field).toHaveValue('Maria Souza')
    expect(address()).toBe('/visitas')

    await userEvent.keyboard('{Enter}')
    expect(address()).toBe(`/visitas?promotor=${MARIA.id}`)
  })

  it('waits for a pause and tells when there is more to find', async () => {
    const queries = serveOptions()
    renderApp('/visitas')
    await userEvent.type(await storeField(), ' aurora ')

    expect(await screen.findByText('Buscando…')).toBeVisible()
    expect(await screen.findByText(/Há mais resultados/)).toBeVisible()
    expect(queries.at(-1)).toBe('name=aurora&active=true&size=10')
    expect(queries.length).toBeLessThanOrEqual(2)
    await userEvent.tab()
    expect(screen.queryByRole('listbox')).not.toBeInTheDocument()
  })

  it('includes inactive promoters only when asked', async () => {
    serveOptions()
    renderApp('/visitas')
    await userEvent.click(await promoterField())
    expect(await findOptions()).toHaveLength(2)

    await userEvent.click(screen.getByLabelText('Incluir promotores inativos'))
    await userEvent.click(await promoterField())

    await waitFor(() => {
      expect(
        within(screen.getByRole('listbox'))
          .getAllByRole('option')
          .map((option) => option.textContent),
      ).toEqual(['Maria Souza', 'Pedro Antigo · inativo', 'Zélia'])
    })
  })

  it('includes inactive stores only when asked', async () => {
    serveOptions()
    renderApp('/visitas')
    await userEvent.click(await storeField())
    expect(await findOptions()).toHaveLength(1)

    await userEvent.click(screen.getByLabelText('Incluir lojas inativas'))
    await userEvent.click(await storeField())

    await waitFor(() => {
      expect(
        within(screen.getByRole('listbox'))
          .getAllByRole('option')
          .map((option) => option.textContent),
      ).toEqual(['Empório Fechado · São Paulo/SP · inativa', 'Mercado Aurora · São Paulo/SP'])
    })
  })

  it('tells when nothing is found or the search fails', async () => {
    server.use(http.get('/api/v1/promoters', () => pageOf([])))
    renderApp('/visitas')
    await userEvent.type(await promoterField(), 'x')
    expect(await screen.findByText('Nada encontrado.')).toBeVisible()

    server.use(http.get('/api/v1/promoters', () => problem(403, 'access-denied', 'Sem permissão.')))
    await userEvent.type(await promoterField(), 'y')
    expect(await screen.findByText(/Não foi possível buscar/)).toBeVisible()
  })
})
