import type { ScheduleVisitRequest } from '@/features/visits/useScheduleVisit'
import type { Choice } from '@/shared/ui/Combobox'

/** Os nomes dos campos são os da API, para que os erros dela apareçam no lugar certo. */
export interface ScheduleFormValues {
  storeId: Choice
  promoterId: Choice
  scheduledDate: string
  notes: string
  checklist: { text: string }[]
}

export const emptySchedule: ScheduleFormValues = {
  storeId: { id: '', text: '' },
  promoterId: { id: '', text: '' },
  scheduledDate: '',
  notes: '',
  checklist: [],
}

export function toScheduleRequest(values: ScheduleFormValues): ScheduleVisitRequest {
  const notes = values.notes.trim()
  return {
    storeId: values.storeId.id,
    promoterId: values.promoterId.id,
    scheduledDate: values.scheduledDate,
    ...(notes && { notes }),
    checklist: filledItems(values.checklist).map(({ text }) => text),
  }
}

/** Na ordem da tela, com o checklist no fim. */
const simpleFields = ['storeId', 'promoterId', 'scheduledDate', 'notes'] as const

type SimpleField = (typeof simpleFields)[number]
export type ScheduleField = SimpleField | `checklist.${number}.text`

/** Campo da tela a que se refere um campo da requisição. Nulo se não houver nenhum. */
export function toFormField(field: string, values: ScheduleFormValues): ScheduleField | null {
  const item = /^checklist\[(\d+)\]/.exec(field)
  if (item) {
    // A requisição não leva os itens em branco: a posição nela pode ser outra
    const sent = filledItems(values.checklist)[Number(item[1])]
    // eslint-disable-next-line @typescript-eslint/restrict-template-expressions -- o tipo do caminho exige o número
    return sent ? `checklist.${sent.index}.text` : null
  }
  return simpleFields.find((name) => name === field) ?? null
}

/** O primeiro campo na ordem da tela, para receber o foco. */
export function firstOnScreen(fields: ScheduleField[]): ScheduleField | undefined {
  return simpleFields.find((name) => fields.includes(name)) ?? fields[0]
}

function filledItems(checklist: ScheduleFormValues['checklist']) {
  return checklist
    .map(({ text }, index) => ({ text: text.trim(), index }))
    .filter(({ text }) => text !== '')
}
