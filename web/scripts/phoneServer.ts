import { readFileSync } from 'node:fs'
import { hostname, networkInterfaces, platform } from 'node:os'
import type { NetworkInterfaceInfo } from 'node:os'
import { execFileSync } from 'node:child_process'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import type { ServerOptions } from 'vite'

/** Onde o certificado do modo celular fica. A pasta está no .gitignore. */
export const CERTIFICATE_DIR = join(dirname(fileURLToPath(import.meta.url)), '..', '.certs')
export const CERTIFICATE_FILE = join(CERTIFICATE_DIR, 'celular.pem')
export const KEY_FILE = join(CERTIFICATE_DIR, 'celular-key.pem')

/** Nome do Mac na rede local, sem o `.local`: é por ele que o iPhone encontra o servidor. */
export function localHostName(): string {
  return platform() === 'darwin'
    ? execFileSync('/usr/sbin/scutil', ['--get', 'LocalHostName'], { encoding: 'utf8' }).trim()
    : hostname().replace(/\.local$/, '')
}

/** Nomes e endereços que o certificado precisa cobrir: o IPv4 de cada rede ativa, fora o do próprio computador. */
export function certificateNames(
  localName: string,
  interfaces: NodeJS.Dict<NetworkInterfaceInfo[]> = networkInterfaces(),
): string[] {
  const addresses = Object.values(interfaces)
    .flat()
    .flatMap((info) => (info?.family === 'IPv4' && !info.internal ? [info.address] : []))
  return [...new Set(['localhost', `${localName}.local`, ...addresses])]
}

/**
 * Servidor de desenvolvimento aberto na rede local, com HTTPS: o Safari só libera a localização em uma página segura.
 *
 * @throws {Error} com o passo a passo, se o certificado ainda não foi criado
 */
export function phoneServer(read: (path: string) => Buffer | string = readFileSync): ServerOptions {
  try {
    return {
      // Com HTTPS, o Vite atende qualquer nome: o certificado já impede que outro site se passe por este
      host: true,
      https: {
        cert: read(CERTIFICATE_FILE),
        key: read(KEY_FILE),
      },
    }
  } catch (cause) {
    throw new Error(
      'Certificado do modo celular não encontrado. Rode "npm run certificado" e siga o "Testar no celular" do README do painel.',
      { cause },
    )
  }
}
