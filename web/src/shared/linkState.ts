import { z } from 'zod'

/** O que uma tela recebe ao ser aberta por um link do painel. */
const linkStateSchema = z.object({
  /** Lista de onde a pessoa veio, com os filtros. */
  backTo: z.string().optional().catch(undefined),
  /** Mensagem a mostrar ao chegar. */
  notice: z.string().optional().catch(undefined),
})

export interface LinkState {
  backTo: string
  notice?: string | undefined
}

/**
 * Quem chega pelo endereço, sem passar por um link, não traz nada.
 *
 * @param list endereço da lista, usado quando não se sabe de onde a pessoa veio
 */
export function readLinkState(state: unknown, list: string): LinkState {
  const { backTo, notice } = linkStateSchema.catch({}).parse(state)
  return { backTo: backTo?.startsWith(list) ? backTo : list, notice }
}
