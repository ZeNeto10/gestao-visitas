import { useSyncExternalStore } from 'react'
import { z } from 'zod'
import { fromException } from '@/shared/api/errors'
import type { components } from '@/shared/api/schema'

export type Role = components['schemas']['CurrentUserResponse']['role']

export interface Session {
  token: string
  /** Perfil gravado no token, que define as permissões até o próximo login. */
  role: Role
  /** Em milissegundos, pelo relógio do navegador. */
  expiresAt: number
}

export interface SessionState {
  session: Session | null
  /** Por que a sessão terminou, para mostrar na tela de login. */
  notice: string | null
  /** Se a própria pessoa saiu: nesse caso, o próximo login começa pela tela inicial. */
  signedOut: boolean
}

const STORAGE_KEY = 'gestao-visitas.session'
const EXPIRED = 'Sua sessão terminou. Entre novamente.'
/** Maior espera aceita pelo setTimeout; acima disso, ele dispararia na hora. */
const MAX_TIMEOUT = 2 ** 31 - 1

const storedSchema = z.object({ token: z.string(), expiresAt: z.number() })
const claimsSchema = z.object({ roles: z.tuple([z.enum(['ADMIN', 'SUPERVISOR', 'PROMOTER'])]) })

const signedOff: SessionState = { session: null, notice: null, signedOut: false }

// A sessão vive na memória. O sessionStorage só a mantém ao recarregar a página, e some ao fechar a aba.
let state = signedOff
let expirationTimer: ReturnType<typeof setTimeout> | undefined
const listeners = new Set<() => void>()

export function getSessionState(): SessionState {
  return state
}

export function subscribeToSession(listener: () => void): () => void {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function useSessionState(): SessionState {
  return useSyncExternalStore(subscribeToSession, getSessionState)
}

/** @throws {ApiError} se o token não tiver o formato combinado com a API */
export function startSession(login: { accessToken: string; expiresIn: number }) {
  const token = login.accessToken
  open({ token, role: readRole(token), expiresAt: Date.now() + login.expiresIn * 1000 })
}

/** Retoma a sessão depois de recarregar a página. Um conteúdo vencido ou adulterado é descartado. */
export function restoreSession() {
  state = signedOff
  try {
    const { token, expiresAt } = storedSchema.parse(
      JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? 'null'),
    )
    if (expiresAt > Date.now()) {
      open({ token, role: readRole(token), expiresAt })
      return
    }
  } catch {
    // Sem sessão guardada, ou com uma que não dá para ler: segue para o login
  }
  forget()
}

export function signOut() {
  close({ session: null, notice: null, signedOut: true })
}

/**
 * Encerra a sessão à revelia da pessoa.
 *
 * @param token sessão a encerrar; se outra já tiver começado, nada acontece. Evita que a resposta atrasada de uma
 *     sessão antiga derrube a nova
 */
export function endSession(token: string, notice = EXPIRED) {
  if (state.session?.token === token) {
    close({ session: null, notice, signedOut: false })
  }
}

function open(session: Session) {
  remember(session)
  scheduleExpiration(session)
  update({ session, notice: null, signedOut: false })
}

function close(next: SessionState) {
  clearTimeout(expirationTimer)
  forget()
  update(next)
}

function update(next: SessionState) {
  state = next
  listeners.forEach((listener) => {
    listener()
  })
}

function scheduleExpiration({ token, expiresAt }: Session) {
  clearTimeout(expirationTimer)
  expirationTimer = setTimeout(
    () => {
      endSession(token)
    },
    Math.min(expiresAt - Date.now(), MAX_TIMEOUT),
  )
}

/** O navegador pode bloquear o armazenamento; a sessão então dura só até recarregar a página. */
function remember({ token, expiresAt }: Session) {
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ token, expiresAt }))
  } catch {
    // Segue só com a memória
  }
}

function forget() {
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch {
    // Nada foi guardado
  }
}

/** Só lê o perfil para montar as telas. Quem confere a assinatura e as permissões é a API. */
function readRole(token: string): Role {
  try {
    const payload = token.split('.')[1] ?? ''
    const json = atob(payload.replaceAll('-', '+').replaceAll('_', '/'))
    return claimsSchema.parse(JSON.parse(json)).roles[0]
  } catch (cause) {
    throw fromException(cause)
  }
}
