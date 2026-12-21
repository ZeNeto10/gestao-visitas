import { LazyStoreMap } from '@/features/stores/LazyStoreMap'
import { useStore } from '@/features/stores/useStore'
import { formatMeters } from '@/features/visits/distance'
import type { Visit } from '@/features/visits/useVisit'
import { LoadError } from '@/shared/ui/LoadError'
import { Loading } from '@/shared/ui/Loading'

/**
 * Posição da loja, raio de check-in e onde o check-in foi feito, no mapa e em texto. A distância e o raio são os
 * que a API registrou no check-in; as visitas iniciadas antes desse registro não têm a distância.
 */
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
  // O banco grava os dois juntos
  const recorded = typeof checkIn?.distanceMeters === 'number'
  const radius = checkIn?.radiusMeters ?? store.effectiveCheckInRadiusMeters
  return (
    <>
      <LazyStoreMap position={store} radiusMeters={radius} checkIn={checkIn} />
      <ul className="mt-3 grid gap-1.5">
        <li className="flex items-center gap-2.5">
          <span
            aria-hidden="true"
            className="size-3.5 shrink-0 rounded-full border-2 border-brand bg-brand-soft"
          />
          Raio de check-in: {formatMeters(radius)}
        </li>
        {checkIn ? (
          <li className="flex items-center gap-2.5">
            <span aria-hidden="true" className="mx-0.5 size-2.5 shrink-0 rounded-full bg-ink" />
            {describeCheckIn(checkIn)}
          </li>
        ) : (
          <li className="text-ink-muted">Nenhum check-in foi feito.</li>
        )}
      </ul>
      {checkIn && (
        <p className="mt-2 text-xs text-ink-muted">
          {recorded
            ? 'A distância e o raio são os do momento do check-in. O mapa mostra a posição atual da loja.'
            : 'Esta visita é anterior ao registro da distância no check-in. O raio é o do cadastro atual da loja.'}
        </p>
      )}
    </>
  )
}

function describeCheckIn({ distanceMeters, accuracy }: NonNullable<Visit['checkIn']>): string {
  const distance =
    distanceMeters === null
      ? 'Check-in feito, sem a distância registrada'
      : `Check-in feito a ${formatMeters(distanceMeters)} da loja`
  return distance + describeAccuracy(accuracy)
}

function describeAccuracy(accuracy: number | null): string {
  return accuracy === null ? '' : ` (precisão do GPS: ${formatMeters(accuracy)})`
}
