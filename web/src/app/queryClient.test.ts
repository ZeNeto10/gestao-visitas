import { describe, expect, it } from 'vitest'
import { createQueryClient, shouldRetry } from '@/app/queryClient'
import { signOut } from '@/features/auth/session'
import { ApiError, type ApiErrorKind } from '@/shared/api/errors'
import { signInAs } from '@/test/session'

describe('queryClient', () => {
  it.each<[ApiErrorKind, boolean]>([
    ['network', true],
    ['unexpected', true],
    ['sessionExpired', false],
    ['forbidden', false],
    ['rateLimited', false],
    ['rejected', false],
  ])('retries a failure of kind %s: %s', (kind, expected) => {
    expect(shouldRetry(0, new ApiError(kind, 'Erro'))).toBe(expected)
  })

  it('gives up after two retries', () => {
    expect(shouldRetry(1, new Error('Erro'))).toBe(true)
    expect(shouldRetry(2, new Error('Erro'))).toBe(false)
  })

  it('discards the data when the session ends, and only then', () => {
    const queryClient = createQueryClient()
    queryClient.setQueryData(['lojas'], ['Mercado'])
    signInAs('SUPERVISOR')
    expect(queryClient.getQueryData(['lojas'])).toEqual(['Mercado'])

    signOut()

    expect(queryClient.getQueryData(['lojas'])).toBeUndefined()
  })
})
