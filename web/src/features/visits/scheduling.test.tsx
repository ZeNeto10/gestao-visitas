import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { pageOf } from '@/test/page'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs } from '@/test/session'
import { MARIA, MERCADO, PEDRO, visitDetail } from '@/test/visits'

const VISITS = '/api/v1/visits'

beforeEach(() => {
  signInAs('SUPERVISOR')
  server.use(
    http.get('/api/v1/promoters', () => pageOf([MARIA])),
    http.get('/api/v1/stores', () => pageOf([MERCADO])),
    http.get('/api/v1/stores/:id', () => HttpResponse.json(MERCADO)),
    http.get('/api/v1/visits/:id', () => HttpResponse.json(visitDetail())),
  )
})

/** Aceita o agendamento e guarda o que foi enviado. */
function accept() {
  const bodies: unknown[] = []
  server.use(
    http.post(VISITS, async ({ request }) => {
      bodies.push(await request.json())
      return HttpResponse.json(visitDetail(), { status: 201 })
    }),
  )
  return bodies
}

async function choose(label: string, text: string, option: RegExp) {
  await userEvent.type(await screen.findByRole('combobox', { name: label }), text)
  await userEvent.click(await screen.findByRole('option', { name: option }))
}

async function fillRequired() {
  await choose('Loja', 'aurora', /Mercado Aurora/)
  await choose('Promotor', 'maria', /Maria Souza/)
  fireEvent.change(screen.getByLabelText('Data'), { target: { value: '2026-12-21' } })
}

/** A lista de opções tem o mesmo nome do campo. */
const field = (label: string) => screen.getByLabelText(label, { selector: 'input' })
const submit = () => userEvent.click(screen.getByRole('button', { name: 'Agendar visita' }))
const addItem = () => userEvent.click(screen.getByRole('button', { name: 'Adicionar item' }))

describe('scheduling a visit', () => {
  it('sends the visit and opens it', async () => {
    const bodies = accept()
    const { address } = renderApp('/visitas?situacao=cancelada')
    await userEvent.click(await screen.findByRole('link', { name: 'Agendar visita' }))
    expect(await screen.findByRole('link', { name: 'Voltar às visitas' })).toHaveAttribute(
      'href',
      '/visitas?situacao=cancelada',
    )
    await fillRequired()
    await userEvent.type(screen.getByLabelText('Observações'), ' Levar catálogo{Enter}novo ')
    await addItem()
    await userEvent.keyboard(' Fotografar {Enter}{Enter}Repor')

    await submit()

    const notice = await screen.findByText('Visita agendada.')
    await waitFor(() => {
      expect(notice).toHaveFocus()
    })
    expect(address()).toBe('/visitas/visita')
    expect(screen.getByRole('heading', { name: 'Visita: Mercado Aurora' })).toBeVisible()
    expect(screen.getByRole('link', { name: 'Voltar às visitas' })).toHaveAttribute(
      'href',
      '/visitas?situacao=cancelada',
    )
    expect(bodies).toEqual([
      {
        storeId: MERCADO.id,
        promoterId: MARIA.id,
        scheduledDate: '2026-12-21',
        notes: 'Levar catálogo\nnovo',
        checklist: ['Fotografar', 'Repor'],
      },
    ])
  })

  it('needs only the store, the promoter and the date', async () => {
    const bodies = accept()
    renderApp('/visitas/nova')
    await fillRequired()
    await submit()

    await screen.findByText(/Visita agendada/)
    expect(bodies).toEqual([
      {
        storeId: MERCADO.id,
        promoterId: MARIA.id,
        scheduledDate: '2026-12-21',
        checklist: [],
      },
    ])
  })

  it('shows what is missing and focuses the first field', async () => {
    const bodies = accept()
    renderApp('/visitas/nova')
    await screen.findByLabelText('Data')
    await submit()

    expect(await screen.findByText('Escolha uma loja da lista.')).toBeVisible()
    expect(screen.getByText('Escolha um promotor da lista.')).toBeVisible()
    expect(screen.getByLabelText('Data')).toHaveAccessibleDescription('Informe a data.')
    expect(screen.getByRole('combobox', { name: 'Loja' })).toHaveFocus()
    expect(bodies).toEqual([])
  })

  it('is not offered to the ADMIN', async () => {
    signInAs('ADMIN')
    renderApp('/visitas')
    await screen.findByText('Nenhuma visita cadastrada.')
    expect(screen.queryByRole('link', { name: 'Agendar visita' })).not.toBeInTheDocument()
  })
})

describe('refused scheduling', () => {
  const refuse = (response: () => ReturnType<typeof problem>) => {
    server.use(http.post(VISITS, response))
  }

  it('shows the errors of the API in the fields and keeps what was typed', async () => {
    refuse(() =>
      problem(400, 'validation-error', 'Um ou mais campos são inválidos.', {
        errors: [
          { field: 'checklist[1]', message: 'não deve conter caracteres de controle' },
          { field: 'scheduledDate', message: 'valor com formato inválido' },
        ],
      }),
    )
    renderApp('/visitas/nova')
    await fillRequired()
    await addItem()
    await userEvent.keyboard('Primeiro{Enter}{Enter}Terceiro')
    await submit()

    await waitFor(() => {
      expect(screen.getByLabelText('Item 3')).toHaveAccessibleDescription(
        'não deve conter caracteres de controle',
      )
    })
    expect(screen.getByLabelText('Data')).toHaveAccessibleDescription('valor com formato inválido')
    expect(screen.getByLabelText('Data')).toHaveFocus()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    expect(screen.getByRole('combobox', { name: 'Loja' })).toHaveValue('Mercado Aurora')
    expect(screen.getByRole('combobox', { name: 'Promotor' })).toHaveValue('Maria Souza')
    expect(screen.getByLabelText('Item 1')).toHaveValue('Primeiro')
  })

  it.each([
    [422, 'scheduledDate', 'Data', 'A visita não pode ser agendada para uma data passada.'],
    [422, 'scheduledDate', 'Data', 'A visita só pode ser agendada com até 1 ano de antecedência.'],
    [409, 'scheduledDate', 'Data', 'Este promotor já tem uma visita a esta loja nesta data.'],
    [422, 'storeId', 'Loja', 'A loja está inativa e não pode receber visitas.'],
    [404, 'storeId', 'Loja', 'Loja não encontrada.'],
    [
      422,
      'promoterId',
      'Promotor',
      'A visita só pode ser agendada para um usuário ativo com perfil de promotor.',
    ],
    [404, 'promoterId', 'Promotor', 'Promotor não encontrado.'],
  ])('shows a %i about %s in the field "%s": %s', async (status, name, label, message) => {
    refuse(() =>
      problem(status, 'business-rule-violation', message, { errors: [{ field: name, message }] }),
    )
    const { address } = renderApp('/visitas/nova')
    await fillRequired()
    await userEvent.type(screen.getByLabelText('Observações'), 'Levar catálogo')
    await addItem()
    await userEvent.keyboard('Fotografar')
    await submit()

    await waitFor(() => {
      expect(field(label)).toHaveAccessibleDescription(message)
    })
    expect(field(label)).toBeInvalid()
    expect(field(label)).toHaveFocus()
    // Só junto do campo, sem repetir perto do botão
    expect(screen.getAllByText(message)).toHaveLength(1)
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    expect(address()).toBe('/visitas/nova')
    expect(field('Loja')).toHaveValue('Mercado Aurora')
    expect(field('Promotor')).toHaveValue('Maria Souza')
    expect(screen.getByLabelText('Data')).toHaveValue('2026-12-21')
    expect(screen.getByLabelText('Observações')).toHaveValue('Levar catálogo')
    expect(screen.getByLabelText('Item 1')).toHaveValue('Fotografar')
  })

  it('can be sent again after a conflict solved in another field', async () => {
    const message = 'Este promotor já tem uma visita a esta loja nesta data.'
    refuse(() =>
      problem(409, 'conflict', message, { errors: [{ field: 'scheduledDate', message }] }),
    )
    renderApp('/visitas/nova')
    await fillRequired()
    await submit()
    expect(await screen.findByText(message)).toBeVisible()

    const bodies = accept()
    server.use(http.get('/api/v1/promoters', () => pageOf([PEDRO])))
    await userEvent.clear(field('Promotor'))
    await choose('Promotor', 'pedro', new RegExp(PEDRO.name))
    await submit()

    expect(await screen.findByText(/Visita agendada/)).toBeVisible()
    expect(bodies).toEqual([expect.objectContaining({ promoterId: PEDRO.id })])
  })

  it('shows near the button what belongs to no field', async () => {
    refuse(() =>
      problem(400, 'validation-error', 'Um ou mais campos são inválidos.', {
        errors: [
          { field: 'checklist', message: 'x' },
          { field: 'checklist[9]', message: 'y' },
          { field: 'notes', message: 'observação inválida' },
        ],
      }),
    )
    renderApp('/visitas/nova')
    await fillRequired()
    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('Um ou mais campos são inválidos.')
    expect(screen.getByLabelText('Observações')).toHaveFocus()
  })

  it('can be sent again after a failure', async () => {
    refuse(() => problem(403, 'access-denied', 'Seu usuário não está mais ativo.'))
    renderApp('/visitas/nova')
    await fillRequired()
    await submit()
    expect(await screen.findByRole('alert')).toHaveTextContent('Seu usuário não está mais ativo.')

    let requests = 0
    server.use(
      http.post(VISITS, async () => {
        requests++
        await delay(50)
        return HttpResponse.json(visitDetail(), { status: 201 })
      }),
    )
    await submit()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    // Um segundo envio enquanto o primeiro roda não agenda duas vezes
    const form = screen.getByRole('button', { name: 'Agendando…' }).closest('form')
    if (form) fireEvent.submit(form)

    expect(await screen.findByText(/Visita agendada/)).toBeVisible()
    expect(requests).toBe(1)
  })
})

describe('checklist', () => {
  it('can have items removed, with the focus kept', async () => {
    renderApp('/visitas/nova')
    await screen.findByLabelText('Data')
    await addItem()
    await userEvent.keyboard('Um{Enter}Dois{Enter}Três')

    await userEvent.click(screen.getByRole('button', { name: 'Remover item 2' }))

    const items = within(screen.getByRole('group', { name: 'Checklist' }))
    expect(items.getAllByRole('textbox').map((item) => (item as HTMLInputElement).value)).toEqual([
      'Um',
      'Três',
    ])
    expect(items.getByRole('button', { name: 'Adicionar item' })).toHaveFocus()
  })

  it('stops at the limit of the API', async () => {
    renderApp('/visitas/nova')
    await screen.findByLabelText('Data')
    const add = screen.getByRole('button', { name: 'Adicionar item' })
    for (let item = 0; item < 51; item++) {
      fireEvent.click(add)
    }
    fireEvent.keyDown(screen.getByLabelText('Item 50'), { key: 'Enter' })

    expect(await screen.findByText('Limite de 50 itens atingido.')).toBeVisible()
    expect(add).toHaveAttribute('aria-disabled', 'true')
    expect(screen.queryByLabelText('Item 51')).not.toBeInTheDocument()
  })
})
