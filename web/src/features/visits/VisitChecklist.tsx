import type { Visit } from '@/features/visits/useVisit'
import { describePending } from '@/features/visits/visitStatus'

export function VisitChecklist({ visit }: { visit: Visit }) {
  const { checklist } = visit
  // Antes do check-in, ninguém poderia ter feito os itens: dizer "pendente" pareceria uma falha
  const started = visit.checkIn !== null

  if (checklist.length === 0) {
    return <p className="text-ink-muted">Esta visita não tem checklist.</p>
  }
  return (
    <>
      {started && <p className="mb-2">{summarize(visit)}</p>}
      <ul aria-label="Itens do checklist" className="border-y border-line bg-surface">
        {checklist.map(({ id, description, done }) => (
          <li
            key={id}
            className="flex items-baseline justify-between gap-4 border-b border-line px-3 py-2 last:border-b-0"
          >
            <span className="min-w-0 wrap-anywhere">{description}</span>
            {started && (
              <span className={done ? 'font-medium text-brand' : 'text-ink-muted'}>
                {done ? 'Feito' : 'Pendente'}
              </span>
            )}
          </li>
        ))}
      </ul>
    </>
  )
}

function summarize({ checklist, pendingItemsCount }: Visit): string {
  if (pendingItemsCount === null) {
    const done = checklist.filter((item) => item.done).length
    return `${String(done)} de ${String(checklist.length)} feitos até agora.`
  }
  return pendingItemsCount === 0
    ? 'Concluída sem pendências.'
    : `Concluída com ${describePending(pendingItemsCount)}.`
}
