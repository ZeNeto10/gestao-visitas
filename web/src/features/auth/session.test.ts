import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import {
  endSession,
  getSessionState,
  restoreSession,
  signOut,
  startSession,
  subscribeToSession,
} from '@/features/auth/session'
import { tokenFor, tokenWith } from '@/test/session'

const KEY = 'gestao-visitas.session'
const EXPIRED = 'Sua sessão terminou. Entre novamente.'
const token = tokenFor('SUPERVISOR')

function start(expiresIn = 3600) {
  startSession({ accessToken: token, expiresIn })
}

beforeEach(() => {
  vi.useFakeTimers({ now: new Date('2026-12-21T12:00:00Z') })
})

afterEach(() => {
  vi.useRealTimers()
})

describe('start', () => {
  it('reads the role from the token', () => {
    start()

    expect(getSessionState()).toEqual({
      session: { token, role: 'SUPERVISOR', expiresAt: Date.parse('2026-12-21T13:00:00Z') },
      notice: null,
      signedOut: false,
    })
  })

  it('never uses localStorage', () => {
    start()

    expect(localStorage).toHaveLength(0)
    expect(sessionStorage.getItem(KEY)).toContain(token)
  })

  it.each([
    ['is not a JWT', 'abc'],
    ['has no valid JSON', 'a.b.c'],
    ['has no role', tokenWith({ sub: '1' })],
    ['has an unknown role', tokenWith({ roles: ['MANAGER'] })],
  ])('refuses a token that %s', (_, accessToken) => {
    expect(() => {
      startSession({ accessToken, expiresIn: 3600 })
    }).toThrow('O servidor não respondeu como esperado.')
    expect(getSessionState().session).toBeNull()
  })

  it('works in memory when the browser blocks the storage', () => {
    const blocked = () => {
      throw new DOMException('Bloqueado', 'SecurityError')
    }
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(blocked)
    vi.spyOn(Storage.prototype, 'removeItem').mockImplementation(blocked)

    start()
    expect(getSessionState().session?.token).toBe(token)

    signOut()
    expect(getSessionState().session).toBeNull()
  })
})

describe('expiration', () => {
  it('ends the session at the exact time', () => {
    start(60)

    vi.advanceTimersByTime(59_999)
    expect(getSessionState().session).not.toBeNull()
    vi.advanceTimersByTime(1)

    expect(getSessionState()).toEqual({ session: null, notice: EXPIRED, signedOut: false })
    expect(sessionStorage.getItem(KEY)).toBeNull()
  })

  it('counts from the last login', () => {
    start(60)
    vi.advanceTimersByTime(50_000)
    start(60)
    vi.advanceTimersByTime(50_000)

    expect(getSessionState().session).not.toBeNull()
  })

  it('does not end a very long session at once', () => {
    start(60 * 60 * 24 * 60)
    vi.advanceTimersByTime(1000)

    expect(getSessionState().session).not.toBeNull()
  })
})

describe('restore', () => {
  it('keeps the session and its expiration after a reload', () => {
    start(60)
    const before = getSessionState()
    vi.advanceTimersByTime(30_000)

    restoreSession()

    expect(getSessionState()).toEqual(before)
    vi.advanceTimersByTime(30_000)
    expect(getSessionState().notice).toBe(EXPIRED)
  })

  it.each([
    ['nothing', null],
    ['invalid JSON', '{'],
    ['another format', '{"token":1}'],
    ['a forged token', '{"token":"abc","expiresAt":9999999999999}'],
    [
      'an expired session',
      JSON.stringify({ token, expiresAt: Date.parse('2026-12-21T12:00:00Z') }),
    ],
  ])('starts signed off with %s stored', (_, stored) => {
    if (stored) sessionStorage.setItem(KEY, stored)

    restoreSession()

    expect(getSessionState()).toEqual({ session: null, notice: null, signedOut: false })
    expect(sessionStorage.getItem(KEY)).toBeNull()
  })
})

describe('end', () => {
  it('forgets everything when the person signs out', () => {
    start()

    signOut()

    expect(getSessionState()).toEqual({ session: null, notice: null, signedOut: true })
    expect(sessionStorage.getItem(KEY)).toBeNull()
  })

  it('ignores a late answer about a previous session', () => {
    start()

    endSession(tokenFor('SUPERVISOR', 'antiga'))

    expect(getSessionState().session?.token).toBe(token)
  })

  it('notifies only who is still listening', () => {
    const listener = vi.fn()
    const unsubscribe = subscribeToSession(listener)
    start()
    unsubscribe()
    signOut()

    expect(listener).toHaveBeenCalledOnce()
  })
})
