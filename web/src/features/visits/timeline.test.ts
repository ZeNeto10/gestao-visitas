import { describe, expect, it, vi } from 'vitest'
import { distanceInMeters, formatMeters } from '@/features/visits/distance'
import { formatMoment, today } from '@/features/visits/formatDate'
import { timelineOf, type Viewer } from '@/features/visits/timeline'
import { visitDetail } from '@/test/visits'

const SUPERVISOR: Viewer = { id: '2', role: 'SUPERVISOR' }
const ADMIN: Viewer = { id: '1', role: 'ADMIN' }
const at = '2026-12-21T13:05:00Z'
const checkIn = { at, latitude: -23.56, longitude: -46.65, accuracy: null }

describe('timeline', () => {
  it('starts with who scheduled the visit', () => {
    expect(timelineOf(visitDetail(), SUPERVISOR)).toEqual([
      { title: 'Agendada', at: '2026-12-19T15:00:00Z', author: 'Bruno Barbosa' },
    ])
  })

  it('goes from the check-in to the check-out', () => {
    const checkOut = { at: '2026-12-21T14:20:00Z', latitude: null, longitude: null, accuracy: null }
    const visit = visitDetail({ status: 'COMPLETED', checkIn, checkOut })

    expect(timelineOf(visit, SUPERVISOR).slice(1)).toEqual([
      { title: 'Check-in', at },
      { title: 'Check-out', at: checkOut.at },
    ])
  })

  it('shows who closed the visit in place of the check-out', () => {
    const visit = visitDetail({
      status: 'COMPLETED',
      checkIn,
      closedBySupervisor: true,
      closure: { at: '2026-12-22T11:00:00Z', by: { id: '9', name: 'Carla Costa' } },
      statusReason: 'Esqueceu o check-out',
    })

    expect(timelineOf(visit, SUPERVISOR).slice(2)).toEqual([
      {
        title: 'Encerrada pelo supervisor',
        at: '2026-12-22T11:00:00Z',
        author: 'Carla Costa',
        reason: 'Esqueceu o check-out',
      },
    ])
  })

  it.each([
    ['Você', SUPERVISOR, { at, byId: '2' }],
    ['Outro supervisor', SUPERVISOR, { at, byId: '9' }],
    ['Sistema', SUPERVISOR, { at, byId: null }],
    ['Não informado', SUPERVISOR, null],
    ['Um supervisor', ADMIN, { at, byId: '2' }],
    ['Sistema', ADMIN, { at, byId: null }],
    ['Não informado', ADMIN, null],
    // Enquanto não se sabe quem está vendo
    ['Um supervisor', { id: undefined, role: 'SUPERVISOR' } satisfies Viewer, { at, byId: '2' }],
  ])('names the author of a dismissal as "%s" to %o', (author, viewer, dismissal) => {
    const canceled = visitDetail({ status: 'CANCELED', dismissal, statusReason: 'Reforma' })
    const missed = visitDetail({ status: 'MISSED', dismissal })
    const when = dismissal ? at : null

    expect(timelineOf(canceled, viewer)[1]).toEqual({
      title: 'Cancelada',
      at: when,
      author,
      reason: 'Reforma',
    })
    expect(timelineOf(missed, viewer)[1]).toMatchObject({ title: 'Não realizada', author })
  })
})

describe('distance', () => {
  it('matches the one the API uses in the check-in', () => {
    const store = { latitude: -23.5, longitude: -46.6 }
    const north = (meters: number) => ({ ...store, latitude: -23.5 + meters / 111_194.93 })

    expect(distanceInMeters(store, store)).toBe(0)
    expect(distanceInMeters(north(500), store)).toBeCloseTo(500, 1)
    expect(formatMeters(distanceInMeters(north(100.2), store))).toBe('101 m')
    expect(formatMeters(1500)).toBe('1.500 m')
  })
})

describe('dates', () => {
  it('follow the time zone of the browser', () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-21T02:00:00Z') })
    expect(today()).toBe('2026-12-20')
    vi.useRealTimers()
    expect(formatMoment(at)).toBe('21/12/2026, 10:05')
  })
})
