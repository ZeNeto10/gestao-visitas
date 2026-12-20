import { useEffect, useState } from 'react'
import type { Session } from '@/features/auth/session'

const MINUTE = 60_000
const WARNING_TIME = 5 * MINUTE
/** Maior espera aceita pelo setTimeout; acima disso, ele dispararia na hora. */
const MAX_TIMEOUT = 2 ** 31 - 1

/**
 * Avisa que a sessão está perto do fim, para dar tempo de salvar. Não há como renová-la: a API não tem refresh token.
 *
 * Não bloqueia a tela nem tira o foco de onde a pessoa está.
 */
export function SessionWarning({ session }: { session: Session }) {
  const minutes = useMinutesToWarn(session.expiresAt)

  return (
    <>
      {/* Sempre na página, para o leitor de tela perceber a mudança. Fala no início e no último minuto, e não a cada um */}
      <p role="status" aria-label="Aviso de sessão" className="sr-only">
        {minutes !== null && message(minutes === 1 ? 1 : 'alguns')}
      </p>
      {minutes !== null && (
        <p
          data-session-warning
          className="sticky top-0 z-10 -mx-4 -mt-5 mb-5 border-b border-brand bg-brand-soft px-4 py-2.5 md:-mx-8 md:-mt-7 md:mb-7 md:px-8"
        >
          {message(minutes)}
        </p>
      )}
    </>
  )
}

function message(minutes: number | 'alguns'): string {
  const time = minutes === 1 ? 'menos de 1 minuto' : `${String(minutes)} minutos`
  return `Sua sessão termina em ${time}. Salve o que estiver fazendo: depois, será preciso entrar de novo.`
}

/** Minutos que faltam, arredondados para cima, ou nulo enquanto ainda não é hora de avisar. */
function useMinutesToWarn(expiresAt: number): number | null {
  const [now, setNow] = useState(() => Date.now())

  useEffect(() => {
    const remaining = expiresAt - Date.now()
    if (remaining <= 0) {
      return undefined
    }
    const untilNextChange =
      remaining > WARNING_TIME ? remaining - WARNING_TIME : remaining % MINUTE || MINUTE
    const timer = setTimeout(
      () => {
        setNow(Date.now())
      },
      Math.min(untilNextChange, MAX_TIMEOUT),
    )
    return () => {
      clearTimeout(timer)
    }
  }, [expiresAt, now])

  const remaining = expiresAt - now
  return remaining > WARNING_TIME ? null : Math.max(1, Math.ceil(remaining / MINUTE))
}
