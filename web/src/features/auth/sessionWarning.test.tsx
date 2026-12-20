import { act, render, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { SessionWarning } from '@/features/auth/SessionWarning'

const MINUTE = 60_000
const NOW = Date.parse('2026-12-21T12:00:00Z')

function renderWarning(expiresInMinutes: number) {
  const expiresAt = NOW + expiresInMinutes * MINUTE
  render(<SessionWarning session={{ token: 'token', role: 'SUPERVISOR', expiresAt }} />)
}

function advance(milliseconds: number) {
  act(() => {
    vi.advanceTimersByTime(milliseconds)
  })
}

const visible = () => document.querySelector('[data-session-warning]')?.textContent
const spoken = () => screen.getByRole('status', { name: 'Aviso de sessão' }).textContent

beforeEach(() => {
  vi.useFakeTimers({ now: NOW })
})

afterEach(() => {
  vi.useRealTimers()
})

describe('session warning', () => {
  it('appears exactly 5 minutes before the end', () => {
    renderWarning(60)

    advance(55 * MINUTE - 1)
    expect(visible()).toBeUndefined()
    expect(spoken()).toBe('')

    advance(1)
    expect(visible()).toBe(
      'Sua sessão termina em 5 minutos. Salve o que estiver fazendo: depois, será preciso entrar de novo.',
    )
  })

  it('counts down the minutes', () => {
    renderWarning(60)
    advance(55 * MINUTE)

    advance(MINUTE - 1)
    expect(visible()).toContain('em 5 minutos')
    advance(1)
    expect(visible()).toContain('em 4 minutos')
    advance(MINUTE)
    advance(MINUTE)
    expect(visible()).toContain('em 2 minutos')
    advance(MINUTE)
    expect(visible()).toContain('em menos de 1 minuto')
  })

  it('stops counting when the time is over', () => {
    renderWarning(1)
    advance(MINUTE)

    expect(visible()).toContain('em menos de 1 minuto')
    expect(vi.getTimerCount()).toBe(0)
  })

  it('speaks only when it appears and in the last minute', () => {
    renderWarning(60)
    const messages = new Set<string | null>()
    for (let i = 0; i < 59; i++) {
      advance(MINUTE)
      messages.add(spoken())
    }

    expect([...messages]).toEqual([
      '',
      expect.stringContaining('em alguns minutos'),
      expect.stringContaining('em menos de 1 minuto'),
    ])
  })

  it('shows the time left when the page is reloaded near the end', () => {
    renderWarning(2.5)

    expect(visible()).toContain('em 3 minutos')
    advance(MINUTE / 2)
    expect(visible()).toContain('em 2 minutos')
  })

  it('does not appear early in a very long session', () => {
    renderWarning(60 * 24 * 60)
    advance(MINUTE)

    expect(visible()).toBeUndefined()
  })
})
