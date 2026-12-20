import { act, fireEvent, render, screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { LazyStoreMap } from '@/features/stores/LazyStoreMap'
import StoreMap, { type Position } from '@/features/stores/StoreMap'

const paulista: Position = { latitude: -23.561414, longitude: -46.655881 }
const pin = () => document.querySelector('.leaflet-marker-icon')
const circle = () =>
  document.querySelector('path.leaflet-interactive, path.fill-brand.stroke-brand')
const dot = () => document.querySelector('path.fill-ink')
const tiles = () => [...document.querySelectorAll('img.leaflet-tile')]

beforeEach(() => {
  // O jsdom não calcula tamanhos, e o Leaflet depende deles
  vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(600)
  vi.spyOn(HTMLElement.prototype, 'clientHeight', 'get').mockReturnValue(400)
})

describe('store map', () => {
  it('always credits OpenStreetMap', () => {
    render(<StoreMap position={null} radiusMeters={null} onMove={vi.fn()} />)

    expect(screen.getByRole('link', { name: 'colaboradores do OpenStreetMap' })).toHaveAttribute(
      'href',
      'https://www.openstreetmap.org/copyright',
    )
    expect(screen.getByRole('button', { name: 'Aproximar' })).toBeInTheDocument()
    expect(pin()).not.toBeInTheDocument()
  })

  it('draws the pin and the circle, and follows the changes', () => {
    const props = { onMove: vi.fn() }
    const { rerender } = render(<StoreMap position={paulista} radiusMeters={100} {...props} />)
    expect(pin()).toBeInTheDocument()
    const small = circle()?.getAttribute('d')
    expect(small).toBeTruthy()

    rerender(<StoreMap position={paulista} radiusMeters={200} {...props} />)
    expect(circle()?.getAttribute('d')).not.toBe(small)

    rerender(<StoreMap position={paulista} radiusMeters={null} {...props} />)
    expect(circle()).not.toBeInTheDocument()
    expect(pin()).toBeInTheDocument()

    rerender(<StoreMap position={null} radiusMeters={200} {...props} />)
    expect(pin()).not.toBeInTheDocument()
  })

  it('goes to a distant position only after the typing stops', () => {
    vi.useFakeTimers()
    const props = { radiusMeters: 100, onMove: vi.fn() }
    const { rerender } = render(<StoreMap position={paulista} {...props} />)
    const before = tiles().map((tile) => tile.getAttribute('src'))

    rerender(<StoreMap position={{ latitude: -3.1, longitude: -60 }} {...props} />)
    act(() => {
      vi.advanceTimersByTime(399)
    })
    expect(tiles().map((tile) => tile.getAttribute('src'))).toEqual(before)
    act(() => {
      vi.advanceTimersByTime(300)
    })
    expect(tiles().map((tile) => tile.getAttribute('src'))).not.toEqual(before)
    vi.useRealTimers()
  })

  it('reports the place that was clicked', () => {
    const onMove = vi.fn<(position: Position) => void>()
    render(<StoreMap position={null} radiusMeters={null} onMove={onMove} />)

    fireEvent.click(screen.getByRole('region', { name: 'Mapa da loja' }), {
      clientX: 300,
      clientY: 200,
    })

    const [position] = onMove.mock.calls[0] ?? []
    expect(position?.latitude).toBeCloseTo(-14.2, 0)
    expect(position?.longitude).toBeCloseTo(-51.9, 0)
  })

  it('says when the images do not load, until one does', () => {
    render(<StoreMap position={paulista} radiusMeters={100} onMove={vi.fn()} />)
    const [tile] = tiles()
    if (!tile) throw new Error('Nenhuma imagem do mapa')

    fireEvent.error(tile)
    expect(screen.getByRole('status')).toHaveTextContent('Você pode continuar pelos campos.')

    fireEvent.load(tiles()[1] ?? tile)
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('only shows the place and the check-in when there is nothing to choose', () => {
    const checkIn = { latitude: -23.5615, longitude: -46.6556 }
    const { rerender } = render(
      <StoreMap position={paulista} radiusMeters={100} checkIn={checkIn} />,
    )
    expect(circle()).toBeInTheDocument()
    expect(dot()).toBeInTheDocument()
    expect(pin()).not.toHaveClass('leaflet-marker-draggable')
    fireEvent.click(screen.getByRole('region', { name: 'Mapa da loja' }))

    const [tile] = tiles()
    if (!tile) throw new Error('Nenhuma imagem do mapa')
    fireEvent.error(tile)
    expect(screen.getByRole('status')).toHaveTextContent(
      'As informações dele também estão no texto.',
    )

    rerender(<StoreMap position={paulista} radiusMeters={100} checkIn={null} />)
    expect(dot()).not.toBeInTheDocument()
  })

  it('arrives after the rest of the screen', async () => {
    render(<LazyStoreMap position={paulista} radiusMeters={100} onMove={vi.fn()} />)

    expect(screen.getByText('Carregando o mapa…')).toBeInTheDocument()
    expect(await screen.findByRole('region', { name: 'Mapa da loja' })).toBeInTheDocument()
  })
})
