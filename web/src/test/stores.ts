import type { Store } from '@/features/stores/useStores'

/** Loja de exemplo. O id é o próprio nome, para facilitar a leitura dos testes. */
export function store(name: string, changes: Partial<Store> = {}): Store {
  return {
    id: name,
    name,
    address: 'Avenida Paulista, 1578',
    city: 'São Paulo',
    state: 'SP',
    region: 'Centro',
    latitude: -23.56,
    longitude: -46.65,
    checkInRadiusMeters: null,
    effectiveCheckInRadiusMeters: 100,
    active: true,
    createdAt: '2026-12-19T15:00:00Z',
    ...changes,
  }
}
