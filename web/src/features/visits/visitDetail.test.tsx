import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { StoreMapProps } from '@/features/stores/StoreMap'
import type { Visit } from '@/features/visits/useVisit'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs } from '@/test/session'
import { MERCADO, visitDetail } from '@/test/visits'

// O mapa tem os próprios testes; aqui importa o que a tela lhe passa
const map = vi.hoisted((): { props: unknown } => ({ props: undefined }))
vi.mock('@/features/stores/StoreMap', () => ({
  default: (props: unknown) => {
    map.props = props
    return <div data-testid="map" />
  },
}))

const VISIT = '/api/v1/visits/:id'
const FUTURE = '2999-01-01'
const checkIn = {
  at: '2026-12-21T13:05:00Z',
  latitude: -23.5601,
  longitude: -46.65,
  accuracy: 12.5,
  distanceMeters: 12,
  // Diferente do raio atual da loja, de 100 m
  radiusMeters: 150,
}
const items = [
  { id: 'a', description: 'Fotografar', done: true },
  { id: 'b', description: 'Repor', done: false },
]

/** Responde com a visita e permite trocá-la no meio do teste. */
function serve(initial: Visit) {
  const served = { visit: initial }
  server.use(http.get(VISIT, () => HttpResponse.json(served.visit)))
  return served
}

function refuse(action: string, response: () => ReturnType<typeof problem>) {
  server.use(http.patch(`${VISIT}/${action}`, response))
}

const section = async (name: string) => within(await screen.findByRole('region', { name }))
const click = (name: string) => userEvent.click(screen.getByRole('button', { name }))

/** Abre a pergunta de uma ação. Na página e no diálogo, o botão tem o mesmo nome. */
async function ask(button: string, question: string) {
  await userEvent.click(await screen.findByRole('button', { name: button }))
  const dialog = within(screen.getByRole('dialog', { name: question }))
  return {
    dialog,
    confirm: () => userEvent.click(dialog.getByRole('button', { name: button })),
  }
}

beforeEach(() => {
  signInAs('SUPERVISOR')
  server.use(http.get('/api/v1/stores/:id', () => HttpResponse.json(MERCADO)))
})

describe('visit detail', () => {
  it('shows the data of a scheduled visit', async () => {
    serve(visitDetail({ notes: 'Linha 1\nLinha 2', checklist: items }))
    renderApp('/visitas/visita')

    expect(await screen.findByRole('heading', { level: 1 })).toHaveTextContent('Visita')
    const data = await section('Dados')
    expect(data.getByText('Agendada')).toBeVisible()
    expect(data.getByText('seg., 21/12/2026')).toBeVisible()
    expect(data.getByText('Maria Souza')).toBeVisible()
    expect(data.getByText(/Linha 1/)).toHaveTextContent('Linha 1 Linha 2')
    const checklist = await section('Checklist')
    expect(checklist.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'Fotografar',
      'Repor',
    ])
    const location = await section('Localização')
    expect(await location.findByText('Nenhum check-in foi feito.')).toBeVisible()
    expect(location.getByText('Raio de check-in: 100 m')).toBeVisible()
    expect(screen.getByRole('link', { name: 'Voltar às visitas' })).toHaveAttribute(
      'href',
      '/visitas',
    )
  })

  it('shows where and when the check-in was made', async () => {
    serve(visitDetail({ status: 'IN_PROGRESS', checkIn, checklist: items }))
    renderApp('/visitas/visita')

    const timeline = within(await screen.findByRole('list', { name: 'Linha do tempo' }))
    expect(timeline.getAllByRole('listitem').map((step) => step.textContent)).toEqual([
      'Agendada19/12/2026, 12:00Autor: Bruno Barbosa',
      'Check-in21/12/2026, 10:05',
    ])
    expect(
      await screen.findByText('Check-in feito a 12 m da loja (precisão do GPS: 13 m)'),
    ).toBeVisible()
    await screen.findByTestId('map')
    const { checkIn: shown, radiusMeters, onMove } = map.props as StoreMapProps
    expect(shown).toMatchObject({ latitude: -23.5601, longitude: -46.65 })
    expect(radiusMeters).toBe(150)
    expect(onMove).toBeUndefined()
    const location = await section('Localização')
    expect(location.getByText('Raio de check-in: 150 m')).toBeVisible()
    expect(
      location.getByText(
        'A distância e o raio são os do momento do check-in. O mapa mostra a posição atual da loja.',
      ),
    ).toBeVisible()
    const checklist = await section('Checklist')
    expect(checklist.getByText('1 de 2 feitos até agora.')).toBeVisible()
    expect(checklist.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'FotografarFeito',
      'ReporPendente',
    ])
  })

  it('shows a check-in from before the distance was recorded', async () => {
    const old = { ...checkIn, distanceMeters: null, radiusMeters: null }
    serve(visitDetail({ status: 'IN_PROGRESS', checkIn: old }))
    renderApp('/visitas/visita')

    const location = await section('Localização')
    expect(
      await location.findByText(
        'Check-in feito, sem a distância registrada (precisão do GPS: 13 m)',
      ),
    ).toBeVisible()
    expect(location.getByText('Raio de check-in: 100 m')).toBeVisible()
    expect(
      location.getByText(
        'Esta visita é anterior ao registro da distância no check-in. O raio é o do cadastro atual da loja.',
      ),
    ).toBeVisible()
    await screen.findByTestId('map')
    expect((map.props as StoreMapProps).radiusMeters).toBe(100)
  })

  it.each([
    [0, 'Concluída sem pendências.'],
    [1, 'Concluída com 1 item pendente.'],
    [2, 'Concluída com 2 itens pendentes.'],
  ])('tells about %i pending items', async (pendingItemsCount, summary) => {
    const withoutAccuracy = { ...checkIn, accuracy: null }
    serve(
      visitDetail({
        status: 'COMPLETED',
        checkIn: withoutAccuracy,
        checklist: items,
        pendingItemsCount,
      }),
    )
    renderApp('/visitas/visita')

    expect(await screen.findByText(summary)).toBeVisible()
    expect(await screen.findByText('Check-in feito a 12 m da loja')).toBeVisible()
    expect(screen.queryByRole('region', { name: 'Ações' })).not.toBeInTheDocument()
  })

  it('shows a dismissal from before the author was recorded', async () => {
    serve(visitDetail({ status: 'CANCELED', statusReason: 'Reforma' }))
    renderApp('/visitas/visita')

    const timeline = within(await screen.findByRole('list', { name: 'Linha do tempo' }))
    expect(timeline.getAllByRole('listitem')[1]).toHaveTextContent(
      'CanceladaHorário não informadoAutor: Não informadoMotivo: Reforma',
    )
    expect(screen.getByText('Esta visita não tem checklist.')).toBeVisible()
  })

  it('lets the ADMIN only look', async () => {
    signInAs('ADMIN')
    const dismissal = { at: '2026-12-21T12:00:00Z', byId: '2' }
    serve(visitDetail({ status: 'MISSED', dismissal }))
    renderApp('/visitas/visita')
    expect(await screen.findByText('Autor: Um supervisor')).toBeVisible()

    serve(visitDetail({ id: 'outra' }))
    renderApp('/visitas/outra')
    expect(await screen.findByText('Agendada', { selector: 'span' })).toBeVisible()
    expect(screen.queryByRole('region', { name: 'Ações' })).not.toBeInTheDocument()
  })

  it('keeps working without the position of the store', async () => {
    serve(visitDetail({ allowedActions: ['CANCEL', 'MISS'] }))
    server.use(http.get('/api/v1/stores/:id', () => problem(403, 'access-denied', 'Sem acesso.')))
    renderApp('/visitas/visita')

    const location = await section('Localização')
    expect(await location.findByRole('alert')).toHaveTextContent('Sem acesso.')
    expect(screen.getByRole('button', { name: 'Cancelar visita' })).toBeVisible()
    server.use(http.get('/api/v1/stores/:id', () => HttpResponse.json(MERCADO)))
    await click('Tentar de novo')
    expect(await location.findByText('Raio de check-in: 100 m')).toBeVisible()
  })

  it('tells when the visit does not exist', async () => {
    server.use(http.get(VISIT, () => problem(404, 'resource-not-found', 'Visita não encontrada.')))
    renderApp('/visitas/outra')

    expect(await screen.findByText('Carregando a visita…')).toBeInTheDocument()
    expect(await screen.findByRole('alert')).toHaveTextContent('Visita não encontrada.')
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).not.toBeInTheDocument()
  })

  it('can try again after another failure', async () => {
    server.use(http.get(VISIT, () => problem(403, 'access-denied', 'Sem permissão.')))
    renderApp('/visitas/visita')
    await screen.findByRole('alert')

    serve(visitDetail())
    await click('Tentar de novo')
    expect(await section('Dados')).toBeDefined()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('actions on a visit', () => {
  it.each([
    {
      action: 'cancel',
      button: 'Cancelar visita',
      question: 'Cancelar esta visita?',
      field: 'Motivo',
      before: visitDetail({ allowedActions: ['CANCEL', 'MISS'] }),
      after: 'CANCELED',
      notice: 'Visita cancelada.',
    },
    {
      action: 'miss',
      button: 'Marcar como não realizada',
      question: 'Marcar como não realizada?',
      field: 'Motivo (opcional)',
      before: visitDetail({ allowedActions: ['CANCEL', 'MISS'] }),
      after: 'MISSED',
      notice: 'Visita marcada como não realizada.',
    },
    {
      action: 'close',
      button: 'Encerrar visita',
      question: 'Encerrar esta visita?',
      field: 'Motivo (opcional)',
      before: visitDetail({ status: 'IN_PROGRESS', checkIn, allowedActions: ['CLOSE'] }),
      after: 'COMPLETED',
      notice: 'Visita encerrada.',
    },
  ] as const)('$action asks first and shows the result', async (example) => {
    const served = serve(example.before)
    const bodies: unknown[] = []
    server.use(
      http.patch(`${VISIT}/${example.action}`, async ({ request }) => {
        bodies.push(await request.json())
        served.visit = { ...served.visit, status: example.after, allowedActions: [] }
        return HttpResponse.json(served.visit)
      }),
    )
    renderApp('/visitas/visita')
    const { dialog, confirm } = await ask(example.button, example.question)
    expect(bodies).toEqual([])

    await userEvent.type(dialog.getByLabelText(example.field), ' Loja em reforma ')
    await confirm()

    expect(await screen.findByText(example.notice)).toHaveFocus()
    expect(bodies).toEqual([{ reason: 'Loja em reforma' }])
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Ações' })).not.toBeInTheDocument()
  })

  it('needs a reason only to cancel', async () => {
    serve(visitDetail({ allowedActions: ['CANCEL', 'MISS'] }))
    const bodies: unknown[] = []
    server.use(
      http.patch(`${VISIT}/:action`, async ({ request, params }) => {
        bodies.push([params.action, await request.json()])
        return HttpResponse.json(visitDetail({ status: 'MISSED' }))
      }),
    )
    renderApp('/visitas/visita')
    const cancel = await ask('Cancelar visita', 'Cancelar esta visita?')
    await userEvent.type(cancel.dialog.getByLabelText('Motivo'), '  ')
    await cancel.confirm()
    const reason = cancel.dialog.getByLabelText('Motivo')
    expect(reason).toHaveAccessibleDescription('Informe o motivo.')
    expect(reason).toHaveFocus()
    await userEvent.type(reason, 'x')
    expect(reason).toBeValid()
    await click('Voltar')
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    const miss = await ask('Marcar como não realizada', 'Marcar como não realizada?')
    await miss.confirm()
    await screen.findByText('Visita marcada como não realizada.')
    expect(bodies).toEqual([['miss', { reason: null }]])
  })

  it('offers only the actions of the supervisor that the API allows', async () => {
    serve(visitDetail({ allowedActions: ['CHECK_IN', 'MISS', 'UPDATE_CHECKLIST'] }))
    renderApp('/visitas/visita')

    const actions = within(await screen.findByRole('region', { name: 'Ações' }))
    expect(actions.getAllByRole('button').map((button) => button.textContent)).toEqual([
      'Marcar como não realizada',
    ])
  })

  it('shows no actions when the API allows none', async () => {
    serve(visitDetail({ allowedActions: ['CHECK_IN'] }))
    renderApp('/visitas/visita')

    expect(await screen.findByText('Agendada', { selector: 'span' })).toBeVisible()
    expect(screen.queryByRole('region', { name: 'Ações' })).not.toBeInTheDocument()
  })

  it('does not offer to mark as missed before the date', async () => {
    serve(visitDetail({ scheduledDate: FUTURE, allowedActions: ['CANCEL'] }))
    renderApp('/visitas/visita')

    expect(await screen.findByRole('button', { name: 'Cancelar visita' })).toBeVisible()
    expect(
      screen.queryByRole('button', { name: 'Marcar como não realizada' }),
    ).not.toBeInTheDocument()
    expect(screen.getByText(/a partir de ter., 01\/01\/2999/)).toBeVisible()
  })

  it('shows a refused reason in the field and keeps it', async () => {
    const message = 'não deve conter caracteres de controle'
    serve(visitDetail({ allowedActions: ['CANCEL'] }))
    refuse('cancel', () =>
      problem(400, 'validation-error', 'Um ou mais campos são inválidos.', {
        errors: [{ field: 'reason', message }],
      }),
    )
    renderApp('/visitas/visita')
    const { dialog, confirm } = await ask('Cancelar visita', 'Cancelar esta visita?')
    const reason = dialog.getByLabelText('Motivo')
    await userEvent.type(reason, 'Reforma')
    await confirm()

    await waitFor(() => {
      expect(reason).toHaveAccessibleDescription(message)
    })
    expect(reason).toHaveFocus()
    expect(reason).toHaveValue('Reforma')
    expect(dialog.queryByRole('alert')).not.toBeInTheDocument()
  })

  it.each([
    {
      status: 409,
      type: 'concurrent-update',
      detail: 'O recurso foi alterado por outra requisição.',
      shown: 'Esta visita foi alterada por outra pessoa. Recarregue os dados',
    },
    {
      status: 422,
      type: 'business-rule-violation',
      detail: 'Só é possível cancelar uma visita agendada e ainda não iniciada.',
      shown: 'Só é possível cancelar uma visita agendada e ainda não iniciada.',
    },
  ])('offers to reload after a $status', async ({ status, type, detail, shown }) => {
    const served = serve(visitDetail({ allowedActions: ['CANCEL', 'MISS'] }))
    refuse('cancel', () => problem(status, type, detail))
    renderApp('/visitas/visita')
    const { dialog, confirm } = await ask('Cancelar visita', 'Cancelar esta visita?')
    await userEvent.type(dialog.getByLabelText('Motivo'), 'Reforma')
    await confirm()
    expect(await dialog.findByRole('alert')).toHaveTextContent(shown)
    expect(dialog.queryByRole('button', { name: 'Cancelar visita' })).not.toBeInTheDocument()

    served.visit = visitDetail({ status: 'IN_PROGRESS', checkIn, allowedActions: ['CLOSE'] })
    await click('Recarregar dados')

    expect(await screen.findByText('Dados da visita atualizados.')).toHaveFocus()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Encerrar visita' })).toBeVisible()
  })

  it('tells when the reload fails', async () => {
    serve(visitDetail({ allowedActions: ['CANCEL'] }))
    refuse('cancel', () => problem(409, 'concurrent-update', 'Alterado.'))
    renderApp('/visitas/visita')
    const { dialog, confirm } = await ask('Cancelar visita', 'Cancelar esta visita?')
    await userEvent.type(dialog.getByLabelText('Motivo'), 'Reforma')
    await confirm()
    await dialog.findByRole('alert')

    server.use(http.get(VISIT, () => problem(403, 'access-denied', 'Sem permissão.')))
    await click('Recarregar dados')

    expect(await screen.findByRole('button', { name: 'Tentar de novo' })).toBeVisible()
    expect(screen.queryByText('Dados da visita atualizados.')).not.toBeInTheDocument()
  })

  it('can be tried again after a failure, and runs once', async () => {
    serve(visitDetail({ allowedActions: ['CANCEL'] }))
    refuse('cancel', () => problem(500, 'internal-error', 'Erro inesperado.'))
    renderApp('/visitas/visita')
    const { dialog, confirm } = await ask('Cancelar visita', 'Cancelar esta visita?')
    await userEvent.type(dialog.getByLabelText('Motivo'), 'Reforma')
    await confirm()
    expect(await dialog.findByRole('alert')).toHaveTextContent('Erro inesperado.')
    expect(dialog.getByLabelText('Motivo')).toHaveValue('Reforma')

    let requests = 0
    server.use(
      http.patch(`${VISIT}/cancel`, async () => {
        requests++
        await delay(50)
        return HttpResponse.json(visitDetail({ status: 'CANCELED' }))
      }),
    )
    await confirm()
    await confirm()
    expect(await screen.findByText('Visita cancelada.')).toBeVisible()
    expect(requests).toBe(1)
  })
})
