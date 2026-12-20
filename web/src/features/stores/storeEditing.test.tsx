import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { StoreMapProps } from '@/features/stores/StoreMap'
import type { Store } from '@/features/stores/useStores'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs } from '@/test/session'
import { store } from '@/test/stores'

// O mapa tem os próprios testes; aqui importa o que a tela lhe passa e o que faz com o retorno
const map = vi.hoisted((): { props: unknown } => ({ props: undefined }))
vi.mock('@/features/stores/StoreMap', () => ({
  default: (props: unknown) => {
    map.props = props
    return <div data-testid="map" />
  },
}))
const mapProps = () => map.props as StoreMapProps

const STORES = '/api/v1/stores'
const ID = 'Mercado Paulista'

beforeEach(() => {
  signInAs('SUPERVISOR')
})

function serve(initial: Store) {
  let current = initial
  const bodies: unknown[] = []
  server.use(
    http.get(`${STORES}/:id`, () => HttpResponse.json(current)),
    http.patch(`${STORES}/:id`, async ({ request }) => {
      const body = (await request.json()) as Partial<Store> & { useDefaultCheckInRadius?: boolean }
      bodies.push(body)
      const { useDefaultCheckInRadius, ...changes } = body
      const own = useDefaultCheckInRadius
        ? null
        : (changes.checkInRadiusMeters ?? current.checkInRadiusMeters)
      current = {
        ...current,
        ...changes,
        checkInRadiusMeters: own,
        effectiveCheckInRadiusMeters: own ?? 100,
      }
      return HttpResponse.json(current)
    }),
  )
  return bodies
}

async function replace(label: string, value: string) {
  const field = await screen.findByLabelText(label)
  await userEvent.clear(field)
  await userEvent.type(field, value)
}

const save = () => userEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))

describe('creating a store', () => {
  async function fill() {
    await replace('Nome', 'Mercado Paulista')
    await replace('Endereço', 'Avenida Paulista, 1578')
    await replace('Cidade', 'São Paulo')
    await userEvent.selectOptions(screen.getByLabelText('UF'), 'SP')
    await replace('Região', 'Centro')
    await replace('Latitude', '-23,561414')
    await replace('Longitude', '-46.655881')
  }
  const submit = () => userEvent.click(screen.getByRole('button', { name: 'Cadastrar loja' }))

  it('saves and opens the new store', async () => {
    const bodies: unknown[] = []
    serve(store(ID))
    server.use(
      http.post(STORES, async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json(store(ID), { status: 201 })
      }),
    )
    const { address } = renderApp('/lojas/nova')
    await fill()
    expect(screen.getByLabelText('Padrão (100 m)')).toBeChecked()
    expect(screen.getByText('O check-in será aceito a até 100 m do pino.')).toBeVisible()
    expect(mapProps()).toMatchObject({
      position: { latitude: -23.561414, longitude: -46.655881 },
      radiusMeters: 100,
    })

    await submit()

    expect(await screen.findByText('Loja cadastrada.')).toHaveFocus()
    expect(address()).toBe('/lojas/Mercado Paulista')
    expect(bodies).toEqual([
      {
        name: 'Mercado Paulista',
        address: 'Avenida Paulista, 1578',
        city: 'São Paulo',
        state: 'SP',
        region: 'Centro',
        latitude: -23.561414,
        longitude: -46.655881,
        checkInRadiusMeters: null,
      },
    ])
    expect(await screen.findByLabelText('Padrão (100 m)')).toBeChecked()
    expect(mapProps().radiusMeters).toBe(100)
  })

  it('shows what is missing and focuses the first field', async () => {
    renderApp('/lojas/nova')
    await screen.findByLabelText('Nome')

    await submit()

    expect(await screen.findByText('Informe o nome.')).toBeVisible()
    expect(screen.getByLabelText('UF')).toHaveAccessibleDescription('Escolha a UF.')
    expect(screen.getByLabelText('Nome')).toHaveFocus()
    expect(screen.getByText('A loja ainda não tem uma posição válida.')).toBeVisible()
    expect(mapProps().position).toBeNull()
  })

  it('shows the errors of the API in the fields and keeps what was typed', async () => {
    server.use(
      http.post(STORES, () =>
        problem(400, 'validation-error', 'Um ou mais campos são inválidos.', {
          errors: [{ field: 'city', message: 'não pode ter caracteres de controle' }],
        }),
      ),
    )
    renderApp('/lojas/nova')
    await fill()

    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('Um ou mais campos são inválidos.')
    expect(screen.getByText('não pode ter caracteres de controle')).toBeVisible()
    expect(screen.getByLabelText('Cidade')).toHaveFocus()
    expect(screen.getByLabelText('Nome')).toHaveValue('Mercado Paulista')
  })
})

describe('editing a store', () => {
  it('sends only what changed and shows the result', async () => {
    const bodies = serve(store(ID))
    renderApp(`/lojas/${ID}`)
    await replace('Nome', 'Empório')

    await save()

    expect(await screen.findByText('Alterações salvas.')).toHaveFocus()
    expect(screen.getByRole('heading', { level: 1, name: 'Empório' })).toBeInTheDocument()
    expect(bodies).toEqual([{ name: 'Empório' }])

    await save()
    expect(await screen.findByText('Nada foi alterado.')).toHaveFocus()
    expect(bodies).toHaveLength(1)
  })

  it('updates the circle while the radius is typed', async () => {
    const bodies = serve(store(ID))
    renderApp(`/lojas/${ID}`)
    await screen.findByLabelText('Padrão (100 m)')
    await screen.findByTestId('map')
    expect(mapProps().radiusMeters).toBe(100)

    await userEvent.click(screen.getByLabelText('Próprio desta loja'))
    expect(mapProps().radiusMeters).toBeNull()
    expect(screen.getByText('O círculo aparece quando o raio for válido.')).toBeVisible()
    await userEvent.type(screen.getByLabelText('Raio em metros'), '25')
    expect(mapProps().radiusMeters).toBeNull()
    await userEvent.type(screen.getByLabelText('Raio em metros'), '0')
    expect(mapProps().radiusMeters).toBe(250)
    expect(screen.getByText('O check-in será aceito a até 250 m do pino.')).toBeVisible()

    await save()
    await screen.findByText('Alterações salvas.')
    await userEvent.click(screen.getByLabelText('Padrão (100 m)'))
    expect(mapProps().radiusMeters).toBe(100)
    await save()

    await waitFor(() => {
      expect(bodies).toHaveLength(2)
    })
    expect(bodies).toEqual([{ checkInRadiusMeters: 250 }, { useDefaultCheckInRadius: true }])
  })

  it('follows the settings of the API', async () => {
    serve(store(ID))
    server.use(
      http.get('/api/v1/settings/check-in', () =>
        HttpResponse.json({ defaultRadiusMeters: 250, minRadiusMeters: 200, maxRadiusMeters: 300 }),
      ),
    )
    renderApp(`/lojas/${ID}`)
    expect(await screen.findByLabelText('Padrão (250 m)')).toBeChecked()
    await screen.findByTestId('map')
    expect(mapProps().radiusMeters).toBe(250)

    await userEvent.click(screen.getByLabelText('Próprio desta loja'))
    expect(screen.getByLabelText('Raio em metros')).toHaveAccessibleDescription('De 200 a 300.')
    await replace('Raio em metros', '199')
    await save()

    expect(await screen.findByText('Informe um número inteiro de 200 a 300.')).toBeVisible()
  })

  it('leaves the radius to the API when the settings do not arrive', async () => {
    const bodies = serve(store(ID))
    server.use(
      http.get('/api/v1/settings/check-in', async () => {
        await delay(50)
        return problem(403, 'access-denied', 'Sem permissão.')
      }),
    )
    renderApp(`/lojas/${ID}`)
    expect(await screen.findByText('Carregando o raio padrão e os limites…')).toBeVisible()
    expect(await screen.findByText(/não foi possível consultar o raio padrão/)).toBeVisible()
    expect(screen.getByLabelText('Padrão')).toBeChecked()
    expect(mapProps().radiusMeters).toBeNull()

    await userEvent.click(screen.getByLabelText('Próprio desta loja'))
    await replace('Raio em metros', '250')
    expect(mapProps().radiusMeters).toBeNull()
    await save()

    await screen.findByText('Alterações salvas.')
    expect(bodies).toEqual([{ checkInRadiusMeters: 250 }])
  })

  it('keeps the map and the coordinate fields together', async () => {
    const bodies = serve(store(ID))
    renderApp(`/lojas/${ID}`)
    await replace('Latitude', '-22,9')
    expect(mapProps().position).toEqual({ latitude: -22.9, longitude: -46.65 })

    act(() => {
      mapProps().onMove?.({ latitude: -23.1, longitude: -46.2 })
    })

    expect(screen.getByLabelText('Latitude')).toHaveValue('-23.1')
    expect(screen.getByLabelText('Longitude')).toHaveValue('-46.2')
    expect(mapProps().position).toEqual({ latitude: -23.1, longitude: -46.2 })
    await save()
    await screen.findByText('Alterações salvas.')
    expect(bodies).toEqual([{ latitude: -23.1, longitude: -46.2 }])
  })

  it('explains a refusal without losing the changes', async () => {
    serve(store(ID))
    server.use(
      http.patch(`${STORES}/:id`, async () => {
        await delay(30)
        return problem(403, 'access-denied', 'Você não tem permissão.')
      }),
    )
    renderApp(`/lojas/${ID}`)
    await replace('Nome', 'Empório')

    await save()

    expect(screen.getByRole('button', { name: 'Salvando…' })).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Você não tem permissão.')
    expect(screen.getByLabelText('Nome')).toHaveValue('Empório')
  })

  it('tells when the store does not exist', async () => {
    server.use(
      http.get(`${STORES}/:id`, () => problem(404, 'resource-not-found', 'Loja não encontrada.')),
    )
    renderApp('/lojas/outra')

    expect(await screen.findByText('Carregando a loja…')).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Loja não encontrada.')
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Voltar às lojas' })).toHaveAttribute('href', '/lojas')
  })

  it('can try again after another failure', async () => {
    server.use(http.get(`${STORES}/:id`, () => problem(403, 'access-denied', 'Sem permissão.')))
    renderApp(`/lojas/${ID}`)
    await screen.findByRole('alert')

    serve(store(ID))
    await userEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }))

    expect(await screen.findByLabelText('Nome')).toHaveValue(ID)
  })
})

describe('deactivating a store', () => {
  const open = async () => {
    await userEvent.click(await screen.findByRole('button', { name: 'Desativar loja' }))
    return screen.findByRole('dialog', { name: 'Desativar esta loja?' })
  }

  it.each([
    [0, 'Loja desativada. Nenhuma visita foi cancelada.'],
    [1, 'Loja desativada. 1 visita foi cancelada.'],
    [3, 'Loja desativada. 3 visitas foram canceladas.'],
  ])('tells that %i visits were canceled', async (canceledVisits, message) => {
    serve(store(ID))
    server.use(http.patch(`${STORES}/:id/deactivate`, () => HttpResponse.json({ canceledVisits })))
    renderApp(`/lojas/${ID}`)
    await replace('Nome', 'Nome ainda não salvo')

    const dialog = await open()
    expect(dialog).toHaveAccessibleDescription(/serão canceladas/)
    await userEvent.click(within(dialog).getByRole('button', { name: 'Desativar' }))

    expect(await screen.findByText(message)).toHaveFocus()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Inativa')).toBeInTheDocument()
    expect(screen.getByLabelText('Nome')).toHaveValue('Nome ainda não salvo')
  })

  it('does nothing when canceled', async () => {
    serve(store(ID))
    renderApp(`/lojas/${ID}`)

    await userEvent.click(within(await open()).getByRole('button', { name: 'Cancelar' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    const dialog = await open()
    act(() => {
      dialog.dispatchEvent(new Event('cancel', { cancelable: true }))
    })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByText('Ativa')).toBeInTheDocument()
  })

  it('keeps the question open while it runs and when it fails', async () => {
    serve(store(ID))
    server.use(
      http.patch(`${STORES}/:id/deactivate`, async () => {
        await delay(30)
        return problem(403, 'access-denied', 'Sem permissão.')
      }),
    )
    renderApp(`/lojas/${ID}`)
    const dialog = await open()

    await userEvent.click(within(dialog).getByRole('button', { name: 'Desativar' }))
    act(() => {
      dialog.dispatchEvent(new Event('cancel', { cancelable: true }))
    })

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Sem permissão.')
  })

  it('reactivates without asking', async () => {
    serve(store(ID, { active: false }))
    let failing = true
    server.use(
      http.patch(`${STORES}/:id/activate`, () =>
        failing
          ? problem(403, 'access-denied', 'Sem permissão.')
          : new HttpResponse(null, { status: 204 }),
      ),
    )
    renderApp(`/lojas/${ID}`)
    await userEvent.click(await screen.findByRole('button', { name: 'Reativar loja' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Sem permissão.')

    failing = false
    await userEvent.click(screen.getByRole('button', { name: 'Reativar loja' }))

    expect(
      await screen.findByText('Loja reativada. As visitas canceladas na desativação não voltam.'),
    ).toHaveFocus()
    await waitFor(() => {
      expect(screen.getByText('Ativa')).toBeInTheDocument()
    })
  })
})
