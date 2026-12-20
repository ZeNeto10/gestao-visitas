import { describe, expect, it } from 'vitest'
import { destinationAfterLogin } from '@/app/access'

describe('destinationAfterLogin', () => {
  it.each([
    ['/lojas?name=mercado', '/lojas?name=mercado'],
    ['/visitas/123', '/visitas/123'],
    ['/usuarios', '/visitas'],
    ['/lojas-falsas', '/visitas'],
    ['//example.com/visitas', '/visitas'],
    ['/', '/visitas'],
    ['', '/visitas'],
    [null, '/visitas'],
    [{ pathname: '/lojas' }, '/visitas'],
  ])('sends a supervisor who asked for %j to %s', (requested, destination) => {
    expect(destinationAfterLogin('SUPERVISOR', requested)).toBe(destination)
  })
})
