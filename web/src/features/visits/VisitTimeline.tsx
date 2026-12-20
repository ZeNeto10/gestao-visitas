import { formatMoment } from '@/features/visits/formatDate'
import type { TimelineStep } from '@/features/visits/timeline'

export function VisitTimeline({ steps }: { steps: TimelineStep[] }) {
  return (
    <ol aria-label="Linha do tempo" className="border-l border-field">
      {steps.map(({ title, at, author, reason }) => (
        <li key={title} className="relative pb-5 pl-5 last:pb-0">
          <span
            aria-hidden="true"
            className="absolute top-1.5 -left-[5px] size-[9px] rounded-full bg-brand"
          />
          <p className="font-medium">{title}</p>
          <p className="text-ink-muted tabular-nums">
            {at ? <time dateTime={at}>{formatMoment(at)}</time> : 'Horário não informado'}
          </p>
          {author && <p className="wrap-anywhere text-ink-muted">Autor: {author}</p>}
          {reason && <p className="mt-1 wrap-anywhere">Motivo: {reason}</p>}
        </li>
      ))}
    </ol>
  )
}
