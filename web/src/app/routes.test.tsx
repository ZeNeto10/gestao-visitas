import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ErrorPage } from '@/app/ErrorPage'
import type { Role } from '@/features/auth/session'
import { renderApp } from '@/test/renderApp'
import { signInAs, users } from '@/test/session'

const menus: [Role, string, string[]][] = [
  ['ADMIN', '/usuarios', ['Usuários', 'Visitas', 'Lojas']],
  ['SUPERVISOR', '/visitas', ['Visitas', 'Lojas']],
  ['PROMOTER', '/minhas-visitas', ['Minhas visitas']],
]

describe('navigation by role', () => {
  it.each(menus)('opens the home page and the menu of %s', async (role, home, labels) => {
    signInAs(role)
    const { address } = renderApp('/')

    expect(address()).toBe(home)
    const menu = screen.getByRole('navigation', { name: 'Principal' })
    const links = [...menu.querySelectorAll('a')]
    expect(links.map((link) => link.textContent)).toEqual(labels)
    expect(await within(menu).findByRole('link', { current: 'page' })).toHaveTextContent(
      labels[0] ?? '',
    )
    expect(document.title).toBe(`${labels[0] ?? ''} · Gestão de Visitas`)
    expect(await screen.findByText(users[role].name)).toBeInTheDocument()
  })

  it.each<[Role, string]>([
    ['PROMOTER', '/lojas'],
    ['PROMOTER', '/visitas'],
    ['PROMOTER', '/usuarios'],
    ['SUPERVISOR', '/usuarios'],
    ['SUPERVISOR', '/minhas-visitas'],
    ['ADMIN', '/minhas-visitas'],
    ['ADMIN', '/lojas/nova'],
    ['ADMIN', '/visitas/nova'],
    ['PROMOTER', '/visitas/nova'],
    ['ADMIN', '/lojas/1'],
    ['PROMOTER', '/lojas/1'],
    ['SUPERVISOR', '/minhas-visitas/1'],
    ['ADMIN', '/minhas-visitas/1'],
    ['PROMOTER', '/visitas/1'],
  ])('denies %s access to %s', async (role, path) => {
    signInAs(role)
    renderApp(path)

    expect(screen.getByRole('heading', { level: 1, name: 'Acesso negado' })).toBeInTheDocument()
    await userEvent.click(screen.getByRole('link', { name: 'Voltar ao início' }))
    expect(screen.queryByText('Acesso negado')).not.toBeInTheDocument()
  })

  it('offers a way back from an unknown address', async () => {
    signInAs('SUPERVISOR')
    const { address } = renderApp('/nao-existe')
    expect(screen.getByRole('heading', { name: 'Página não encontrada' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('link', { name: 'Voltar ao início' }))

    expect(address()).toBe('/visitas')
  })
})

describe('layout', () => {
  it('lets keyboard users skip the menu', async () => {
    signInAs('SUPERVISOR')
    renderApp('/')

    await userEvent.tab()

    const skipLink = screen.getByRole('link', { name: 'Ir para o conteúdo' })
    expect(skipLink).toHaveFocus()
    expect(skipLink).toHaveAttribute('href', `#${screen.getByRole('main').id}`)
  })

  it('shows a message in Portuguese when a page breaks', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined)
    const Broken = () => {
      throw new Error('detalhe técnico')
    }
    const router = createMemoryRouter([
      { path: '/', element: <Broken />, errorElement: <ErrorPage /> },
    ])

    render(<RouterProvider router={router} />)

    expect(screen.getByRole('heading', { name: 'Algo deu errado' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
    expect(screen.queryByText(/detalhe técnico/)).not.toBeInTheDocument()
  })
})
