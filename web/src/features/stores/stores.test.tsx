import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse, type DefaultBodyType } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import type { Store } from '@/features/stores/useStores'
import { store } from '@/test/stores'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs } from '@/test/session'

const STORES = '/api/v1/stores'

function page(content: Store[], totalElements = content.length) {
  return HttpResponse.json({
    content,
    page: { number: 0, size: 20, totalElements, totalPages: Math.ceil(totalElements / 20) },
  })
}

type Reply = HttpResponse<DefaultBodyType>

/** Responde às listagens e guarda os filtros recebidos. */
function listWith(respond: (query: URLSearchParams) => Reply | Promise<Reply>) {
  const queries: string[] = []
  server.use(
    http.get(STORES, async ({ request }) => {
      const query = new URL(request.url).searchParams
      queries.push(query.toString())
      return respond(query)
    }),
  )
  return queries
}

const row = (name: string) => screen.findByRole('row', { name: new RegExp(name) })
const summary = () => within(screen.getByRole('region', { name: 'Resultado' })).getByRole('status')

beforeEach(() => {
  signInAs('SUPERVISOR')
})

describe('store list', () => {
  it('shows each store with the radius that applies', async () => {
    const queries = listWith(() =>
      page([
        store('Mercado Paulista'),
        store('Empório Sul', { checkInRadiusMeters: 250, effectiveCheckInRadiusMeters: 250 }),
      ]),
    )
    renderApp('/lojas')

    expect(await row('Mercado Paulista')).toHaveTextContent('100 mpadrão')
    expect(await row('Empório Sul')).toHaveTextContent('250 m')
    expect(await row('Empório Sul')).not.toHaveTextContent('padrão')
    expect(summary()).toHaveTextContent('2 lojas ativas')
    expect(screen.queryByRole('navigation', { name: 'Paginação' })).not.toBeInTheDocument()
    expect(queries).toEqual(['active=true&page=0'])
  })

  it('is also open to the ADMIN', async () => {
    signInAs('ADMIN')
    listWith(() => page([store('Mercado Paulista')]))
    renderApp('/lojas')

    expect(await row('Mercado Paulista')).toBeInTheDocument()
    expect(summary()).toHaveTextContent('1 loja ativa')
  })

  it('shows that it is loading', async () => {
    listWith(async () => {
      await delay(30)
      return page([])
    })
    renderApp('/lojas')

    expect(await screen.findByText('Carregando lojas…')).toHaveAttribute('role', 'status')
    expect(await screen.findByText('Nenhuma loja ativa.')).toBeInTheDocument()
    expect(screen.queryByRole('table')).not.toBeInTheDocument()
  })

  it('explains a failure and tries again', async () => {
    let failing = true
    listWith(() =>
      failing
        ? problem(400, 'validation-error', 'Um ou mais campos são inválidos.')
        : page([store('Mercado Paulista')]),
    )
    renderApp('/lojas')
    expect(await screen.findByRole('alert')).toHaveTextContent('Um ou mais campos são inválidos.')

    failing = false
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await row('Mercado Paulista')).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('editing from the list', () => {
  it('lets the SUPERVISOR open a store and come back to the same list', async () => {
    listWith(() => page([store('Mercado Paulista')]))
    server.use(http.get(`${STORES}/:id`, () => HttpResponse.json(store('Mercado Paulista'))))
    const { address } = renderApp('/lojas?nome=mercado')

    await userEvent.click(await screen.findByRole('link', { name: 'Mercado Paulista' }))
    expect(await screen.findByLabelText('Endereço')).toHaveValue('Avenida Paulista, 1578')
    await userEvent.click(screen.getByRole('link', { name: 'Voltar às lojas' }))

    expect(address()).toBe('/lojas?nome=mercado')
  })

  it('is not offered to the ADMIN', async () => {
    signInAs('ADMIN')
    listWith(() => page([store('Mercado Paulista')]))
    renderApp('/lojas')
    await row('Mercado Paulista')

    expect(screen.queryByRole('link', { name: 'Mercado Paulista' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Nova loja' })).not.toBeInTheDocument()
  })
})

describe('store filters', () => {
  it('go to the address and to the API, starting from the first page', async () => {
    const queries = listWith((query) => page(query.has('name') ? [] : [store('Mercado')], 45))
    const { address } = renderApp('/lojas?pagina=2')
    await row('Mercado')

    await userEvent.type(screen.getByLabelText('Nome'), ' pao ')
    await userEvent.type(screen.getByLabelText('Cidade'), 'São Paulo')
    await userEvent.type(screen.getByLabelText('Região'), 'Centro')
    await userEvent.selectOptions(screen.getByLabelText('Situação'), 'Inativas')
    await userEvent.click(screen.getByRole('button', { name: 'Filtrar' }))

    await waitFor(() => {
      expect(queries).toHaveLength(2)
    })
    expect(new URLSearchParams(address().split('?')[1]).toString()).toBe(
      new URLSearchParams({
        nome: 'pao',
        cidade: 'São Paulo',
        regiao: 'Centro',
        situacao: 'inativas',
      }).toString(),
    )
    expect(Object.fromEntries(new URLSearchParams(queries[1]))).toEqual({
      name: 'pao',
      city: 'São Paulo',
      region: 'Centro',
      active: 'false',
      page: '0',
    })
  })

  it('come from the address and can be cleared', async () => {
    listWith((query) => page(query.has('name') ? [] : [store('Mercado')]))
    const { address } = renderApp('/lojas?nome=xyz&situacao=inativas')

    expect(await screen.findByText('Nenhuma loja encontrada com esses filtros.')).toBeVisible()
    expect(screen.getByLabelText('Nome')).toHaveValue('xyz')
    expect(screen.getByLabelText('Situação')).toHaveDisplayValue('Inativas')

    await userEvent.click(screen.getByRole('link', { name: 'Limpar' }))

    expect(await row('Mercado')).toBeInTheDocument()
    expect(address()).toBe('/lojas')
    expect(screen.getByLabelText('Nome')).toHaveValue('')
    expect(screen.queryByRole('link', { name: 'Limpar' })).not.toBeInTheDocument()
  })
})

describe('store pages', () => {
  it('keep the filters and the previous list while the next one loads', async () => {
    const queries = listWith(async (query) => {
      if (query.get('page') === '0') return page([store('Primeira')], 21)
      await delay(50)
      return page([store('Última')], 21)
    })
    const { address } = renderApp('/lojas?nome=a')
    await row('Primeira')
    expect(screen.getByText('Página 1 de 2')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Anterior' })).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('link', { name: 'Próxima' }))

    expect(summary()).toHaveTextContent('Atualizando a lista…')
    expect(summary()).toHaveFocus()
    expect(await row('Primeira')).toBeInTheDocument()
    expect(await row('Última')).toBeInTheDocument()
    expect(summary()).toHaveTextContent('21 lojas ativas')
    expect(address()).toBe('/lojas?nome=a&pagina=2')
    expect(queries.at(-1)).toBe('name=a&active=true&page=1')
    expect(screen.queryByRole('link', { name: 'Próxima' })).not.toBeInTheDocument()
  })

  it('offer a way out of a page that no longer exists', async () => {
    listWith((query) => page(query.get('page') === '0' ? [store('Mercado')] : [], 1))
    const { address } = renderApp('/lojas?pagina=9')

    await userEvent.click(await screen.findByRole('link', { name: 'Ir para a última' }))

    expect(await row('Mercado')).toBeInTheDocument()
    expect(address()).toBe('/lojas')
  })
})
