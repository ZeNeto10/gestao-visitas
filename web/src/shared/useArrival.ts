import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { readLinkState } from '@/shared/linkState'

/**
 * Lista de onde a pessoa veio e mensagem no topo da tela: a que trouxe ao chegar e as das ações feitas nela.
 *
 * @param list endereço da lista, usado quando não se sabe de onde a pessoa veio
 */
export function useArrival(list: string) {
  const { pathname, state } = useLocation() as { pathname: string; state: unknown }
  const navigate = useNavigate()
  const { backTo, notice: arrivalNotice } = readLinkState(state, list)
  const [notice, setNotice] = useState({ count: 0, text: arrivalNotice })

  // A mensagem de chegada vale uma vez: sem isso, voltaria a aparecer ao recarregar a página
  useEffect(() => {
    if (arrivalNotice) {
      void navigate(pathname, { replace: true, state: { backTo } })
    }
  }, [arrivalNotice, backTo, navigate, pathname])

  return {
    backTo,
    /** `count` muda a cada mensagem: use-o como `key`, para o aviso receber o foco de novo. */
    notice,
    notify: (text: string) => {
      setNotice(({ count }) => ({ count: count + 1, text }))
    },
  }
}
