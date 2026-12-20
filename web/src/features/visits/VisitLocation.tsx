import { LazyStoreMap } from '@/features/stores/LazyStoreMap'
import { useStore } from '@/features/stores/useStore'
import { distanceInMeters, formatMeters } from '@/features/visits/distance'
import type { Visit } from '@/features/visits/useVisit'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'

/** Posição da loja, raio de check-in e onde o check-in foi feito, no mapa e em texto. */
export function VisitLocation({ visit }: { visit: Visit }) {
  const { data: store, error, isFetching, refetch } = useStore(visit.store.id)
  const { checkIn } = visit

  if (!store) {
    return error ? (
      <LoadError
        error={error}
        retrying={isFetching}
        onRetry={() => {
          void refetch()
        }}
      />
    ) : (
      <Loading>Carregando a localização…</Loading>
    )
  }
  return (
    <>
      <LazyStoreMap
        position={store}
        radiusMeters={store.effectiveCheckInRadiusMeters}
        checkIn={checkIn}
      />
      <ul className="mt-3 grid gap-1.5">
        <li className="flex items-center gap-2.5">
          <span
            aria-hidden="true"
            className="size-3.5 shrink-0 rounded-full border-2 border-brand bg-brand-soft"
          />
          Raio de check-in: {formatMeters(store.effectiveCheckInRadiusMeters)}
        </li>
        {checkIn ? (
          <li className="flex items-center gap-2.5">
            <span aria-hidden="true" className="mx-0.5 size-2.5 shrink-0 rounded-full bg-ink" />
            {`Check-in feito a ${formatMeters(distanceInMeters(checkIn, store))} da loja${describeAccuracy(checkIn.accuracy)}`}
          </li>
        ) : (
          <li className="text-ink-muted">Nenhum check-in foi feito.</li>
        )}
      </ul>
      {checkIn && (
        <p className="mt-2 text-xs text-ink-muted">
          A distância e o raio usam o cadastro atual da loja, que pode ter mudado depois da visita.
        </p>
      )}
    </>
  )
}

function describeAccuracy(accuracy: number | null): string {
  return accuracy === null ? '' : ` (precisão do GPS: ${formatMeters(accuracy)})`
}
