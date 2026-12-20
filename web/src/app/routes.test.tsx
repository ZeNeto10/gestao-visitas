import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider, type RouteObject } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import { ErrorPage } from '@/app/ErrorPage'
import { routes } from '@/app/routes'

function renderAt(path: string, tree: RouteObject[] = routes) {
  render(<RouterProvider router={createMemoryRouter(tree, { initialEntries: [path] })} />)
}

describe('rotas', () => {
  it('shows the home page inside the layout', () => {
    renderAt('/')

    expect(screen.getByRole('heading', { level: 1, name: 'Início' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Principal' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Início' })).toHaveAttribute('aria-current', 'page')
    expect(document.title).toBe('Início · Gestão de Visitas')
  })

  it('lets keyboard users skip the menu', async () => {
    renderAt('/')

    await userEvent.tab()

    const skipLink = screen.getByRole('link', { name: 'Ir para o conteúdo' })
    expect(skipLink).toHaveFocus()
    expect(skipLink).toHaveAttribute('href', `#${screen.getByRole('main').id}`)
  })

  it('offers a way back from an unknown address', async () => {
    renderAt('/nao-existe')
    expect(screen.getByRole('heading', { name: 'Página não encontrada' })).toBeInTheDocument()

    await userEvent.click(screen.getByRole('link', { name: 'Voltar ao início' }))

    expect(screen.getByRole('heading', { name: 'Início' })).toBeInTheDocument()
  })

  it('shows a message in Portuguese when a page breaks', () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined)
    const Broken = () => {
      throw new Error('detalhe técnico')
    }

    renderAt('/', [{ path: '/', element: <Broken />, errorElement: <ErrorPage /> }])

    expect(screen.getByRole('heading', { name: 'Algo deu errado' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Recarregar' })).toBeInTheDocument()
    expect(screen.queryByText(/detalhe técnico/)).not.toBeInTheDocument()
  })
})
