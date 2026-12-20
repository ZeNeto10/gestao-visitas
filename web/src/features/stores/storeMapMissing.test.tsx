import { render, screen } from '@testing-library/react'
import { expect, it, vi } from 'vitest'
import { LazyStoreMap } from '@/features/stores/LazyStoreMap'

vi.mock('@/features/stores/StoreMap', () => {
  throw new Error('Falha ao baixar o arquivo')
})

it('keeps the screen working when the map cannot be downloaded', async () => {
  render(<LazyStoreMap position={null} radiusMeters={null} onMove={vi.fn()} />)

  expect(
    await screen.findByText('O mapa não carregou. Você pode continuar pelos campos.'),
  ).toBeInTheDocument()
})
