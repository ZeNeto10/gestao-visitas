import { act, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { delay, http, HttpResponse } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { getSessionState } from '@/features/auth/session'
import { api, request } from '@/shared/api/client'
import { renderApp } from '@/test/renderApp'
import { server } from '@/test/server'
import { problem, signInAs, tokenFor, users } from '@/test/session'

const LOGIN = '/api/v1/auth/login'
const ME = '/api/v1/auth/me'
const EXPIRED = 'Sua sessão terminou. Entre novamente.'

function acceptLogin() {
  const bodies: unknown[] = []
  server.use(
    http.post(LOGIN, async ({ request: received }) => {
      bodies.push(await received.json())
      return HttpResponse.json({
        accessToken: tokenFor('SUPERVISOR'),
        tokenType: 'Bearer',
        expiresIn: 3600,
      })
    }),
    http.get(ME, () => HttpResponse.json(users.SUPERVISOR)),
  )
  return bodies
}

async function submit(email = 'bruno@example.com', password = 'S3nh@Forte') {
  await userEvent.type(await screen.findByLabelText('E-mail'), email)
  await userEvent.type(screen.getByLabelText('Senha'), `${password}{Enter}`)
}

describe('login', () => {
  it('signs in and returns to the requested page', async () => {
    const bodies = acceptLogin()
    const { address } = renderApp('/lojas?name=mercado')
    expect(address()).toBe('/entrar')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()

    await submit('  bruno@example.com ')

    expect(await screen.findByText('Bruno Barbosa')).toBeInTheDocument()
    expect(screen.getByText('Supervisor')).toBeInTheDocument()
    expect(address()).toBe('/lojas?name=mercado')
    expect(bodies).toEqual([{ email: 'bruno@example.com', password: 'S3nh@Forte' }])
  })

  it('asks for the fields before calling the API', async () => {
    renderApp('/entrar')

    await userEvent.click(await screen.findByRole('button', { name: 'Entrar' }))

    expect(await screen.findByText('Informe o e-mail.')).toBeInTheDocument()
    expect(screen.getByLabelText('Senha')).toHaveAccessibleDescription('Informe a senha.')
    expect(screen.getByLabelText('E-mail')).toBeInvalid()
    expect(screen.getByLabelText('E-mail')).toHaveFocus()

    await userEvent.type(screen.getByLabelText('E-mail'), 'bruno')
    expect(await screen.findByText('Informe um e-mail válido.')).toBeInTheDocument()
  })

  it('treats a 401 as wrong credentials, not as an expired session', async () => {
    server.use(
      http.post(LOGIN, () => problem(401, 'invalid-credentials', 'E-mail ou senha inválidos.')),
    )
    renderApp('/entrar')

    await submit()

    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha inválidos.')
    expect(screen.getByLabelText('E-mail')).toHaveValue('bruno@example.com')
  })

  it('shows the messages of the API next to each field', async () => {
    server.use(
      http.post(LOGIN, () =>
        problem(400, 'validation-error', 'Um ou mais campos são inválidos.', {
          errors: [{ field: 'password', message: 'deve ter no máximo 72 bytes' }],
        }),
      ),
    )
    renderApp('/entrar')

    await submit()

    expect(await screen.findByText('deve ter no máximo 72 bytes')).toBeInTheDocument()
    expect(screen.getByLabelText('E-mail')).toBeValid()
  })

  it('ignores a second submission while the first is running', async () => {
    let calls = 0
    server.use(
      http.post(LOGIN, async () => {
        calls++
        await delay(50)
        return problem(401, 'invalid-credentials', 'E-mail ou senha inválidos.')
      }),
    )
    renderApp('/entrar')
    await submit()

    await userEvent.click(await screen.findByRole('button', { name: 'Entrando…' }))
    await screen.findByRole('alert')

    expect(calls).toBe(1)
  })

  it('skips the login page with a session open', () => {
    signInAs('PROMOTER')

    expect(renderApp('/entrar').address()).toBe('/minhas-visitas')
  })
})

describe('end of session', () => {
  it('signs out and starts the next login from the home page', async () => {
    signInAs('SUPERVISOR')
    const { address } = renderApp('/lojas')

    await userEvent.click(screen.getByRole('button', { name: 'Sair' }))

    expect(address()).toBe('/entrar')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    acceptLogin()
    await submit()
    await screen.findByText('Bruno Barbosa')
    expect(address()).toBe('/visitas')
  })

  it('goes back to the login when the API no longer accepts the token', async () => {
    signInAs('SUPERVISOR')
    server.use(http.get(ME, () => problem(401, 'unauthenticated', 'Token inválido.')))

    const { address } = renderApp('/lojas')

    expect(await screen.findByRole('alert')).toHaveTextContent(EXPIRED)
    expect(address()).toBe('/entrar')
  })

  it('ends when the role in the database differs from the token', async () => {
    signInAs('SUPERVISOR')
    server.use(http.get(ME, () => HttpResponse.json({ ...users.SUPERVISOR, role: 'PROMOTER' })))

    renderApp('/')

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Seu perfil de acesso mudou. Entre novamente para continuar.',
    )
  })

  it('notices a role change when the person comes back to the tab', async () => {
    signInAs('SUPERVISOR')
    const { queryClient } = renderApp('/')
    await screen.findByText('Bruno Barbosa')
    server.use(http.get(ME, () => HttpResponse.json({ ...users.SUPERVISOR, role: 'ADMIN' })))

    const later = Date.now() + 31_000
    vi.spyOn(Date, 'now').mockReturnValue(later)
    act(() => {
      window.dispatchEvent(new Event('visibilitychange'))
    })

    expect(await screen.findByRole('alert')).toHaveTextContent('Seu perfil de acesso mudou.')
    expect(queryClient.getQueryCache().getAll()).toHaveLength(0)
  })

  it('ends with the reason of the API when the user was deactivated', async () => {
    signInAs('PROMOTER')
    server.use(
      http.get(ME, () => problem(403, 'access-denied', 'Seu usuário não está mais ativo.')),
    )

    renderApp('/')

    expect(await screen.findByRole('alert')).toHaveTextContent('Seu usuário não está mais ativo.')
  })

  it('keeps the session and the sign out button when only the name fails to load', async () => {
    signInAs('SUPERVISOR')
    let calls = 0
    server.use(
      http.get(ME, () => {
        calls++
        return problem(404, 'resource-not-found', 'Não encontrado.')
      }),
    )

    renderApp('/')
    expect(screen.getByRole('status', { name: 'Carregando seus dados' })).toBeInTheDocument()

    await waitFor(() => {
      expect(
        screen.queryByRole('status', { name: 'Carregando seus dados' }),
      ).not.toBeInTheDocument()
    })
    expect(calls).toBe(1)
    expect(screen.getByText('Supervisor')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Sair' })).toBeInTheDocument()
  })
})

describe('session about to end', () => {
  it('warns on any screen and then goes back to the login', async () => {
    signInAs('SUPERVISOR', 2)
    renderApp('/visitas')
    expect(document.querySelector('[data-session-warning]')).toHaveTextContent(
      'Sua sessão termina em menos de 1 minuto.',
    )

    expect(await screen.findByRole('alert', {}, { timeout: 3000 })).toHaveTextContent(EXPIRED)
    expect(document.querySelector('[data-session-warning]')).not.toBeInTheDocument()
  })

  it('does not warn right after the login', () => {
    signInAs('SUPERVISOR')
    renderApp('/visitas')

    expect(document.querySelector('[data-session-warning]')).not.toBeInTheDocument()
  })
})

describe('token', () => {
  it('goes in every call of the session, and in none without it', async () => {
    const headers: (string | null)[] = []
    signInAs('SUPERVISOR')
    server.use(
      http.get(ME, ({ request: received }) => {
        headers.push(received.headers.get('Authorization'))
        return problem(401, 'unauthenticated', 'Token inválido.')
      }),
    )

    await expect(request(api.GET(ME))).rejects.toMatchObject({ kind: 'sessionExpired' })
    expect(getSessionState()).toMatchObject({ session: null, notice: EXPIRED })
    await expect(request(api.GET(ME))).rejects.toMatchObject({ kind: 'sessionExpired' })

    expect(headers).toEqual([`Bearer ${tokenFor('SUPERVISOR')}`, null])
  })
})
