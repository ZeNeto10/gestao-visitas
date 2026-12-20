import type { NetworkInterfaceInfo } from 'node:os'
import { describe, expect, it } from 'vitest'
import { certificateNames, phoneServer } from './phoneServer'

const address = (address: string, family: 'IPv4' | 'IPv6', internal = false) =>
  ({ address, family, internal }) as NetworkInterfaceInfo

describe('phone certificate', () => {
  it('covers the name of the computer and the address of each network, once', () => {
    const interfaces = {
      lo0: [address('127.0.0.1', 'IPv4', true), address('::1', 'IPv6', true)],
      en0: [address('192.168.0.12', 'IPv4'), address('fe80::1', 'IPv6')],
      en1: [address('10.0.0.5', 'IPv4'), address('192.168.0.12', 'IPv4')],
      off: undefined,
    }

    expect(certificateNames('Mac-de-Ana', interfaces)).toEqual([
      'localhost',
      'Mac-de-Ana.local',
      '192.168.0.12',
      '10.0.0.5',
    ])
  })
})

describe('phone server', () => {
  it('opens to the local network with HTTPS', () => {
    const files: string[] = []
    const server = phoneServer((path) => {
      files.push(path.split('/').slice(-2).join('/'))
      return 'conteúdo'
    })

    expect(server).toEqual({
      host: true,
      https: { cert: 'conteúdo', key: 'conteúdo' },
    })
    expect(files).toEqual(['.certs/celular.pem', '.certs/celular-key.pem'])
  })

  it('explains how to create the certificate when it is missing', () => {
    const missing = () => {
      throw new Error('ENOENT')
    }

    expect(() => phoneServer(missing)).toThrow('Rode "npm run certificado"')
  })
})
