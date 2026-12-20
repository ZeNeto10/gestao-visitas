const formatter = new Intl.DateTimeFormat('pt-BR', {
  weekday: 'short',
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  timeZone: 'UTC',
})

const momentFormatter = new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' })

/** Data e hora de um instante, no fuso do navegador. */
export function formatMoment(instant: string): string {
  return momentFormatter.format(new Date(instant))
}

/** Hoje (AAAA-MM-DD), no fuso do navegador. */
export function today(): string {
  // O sueco escreve a data no formato ISO
  return new Intl.DateTimeFormat('sv-SE').format(new Date())
}

/** Data sem horário (AAAA-MM-DD). Em UTC nas duas pontas, para o fuso do navegador não mudar o dia. */
export function formatDate(date: string): string {
  return formatter.format(new Date(`${date}T00:00:00Z`))
}
