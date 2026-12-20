import { z } from 'zod'

/** O que uma tela de loja recebe ao ser aberta por um link do painel. */
const linkStateSchema = z.object({
  /** Lista de onde a pessoa veio, com os filtros. */
  backTo: z.string().startsWith('/lojas').catch('/lojas'),
  /** Mensagem a mostrar ao chegar. */
  notice: z.string().optional(),
})

export type StoreLinkState = z.infer<typeof linkStateSchema>

/** Quem chega pelo endereço, sem passar por um link, não traz nada. */
export function readLinkState(state: unknown): StoreLinkState {
  return linkStateSchema.catch({ backTo: '/lojas' }).parse(state)
}
