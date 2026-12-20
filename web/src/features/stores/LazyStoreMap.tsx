import { lazy, Suspense } from 'react'
import type { StoreMapProps } from '@/features/stores/StoreMap'
import { withoutMap } from '@/features/stores/withoutMap'

/** O mapa é a parte mais pesada da tela e chega depois dos campos. Se não chegar, a tela segue sem ele. */
const StoreMap = lazy(() =>
  import('@/features/stores/StoreMap').catch(() => ({ default: MapUnavailable })),
)

export function LazyStoreMap(props: StoreMapProps) {
  return (
    <Suspense
      fallback={
        <div className="flex h-72 items-center justify-center border border-line text-ink-muted md:h-96">
          Carregando o mapa…
        </div>
      }
    >
      <StoreMap {...props} />
    </Suspense>
  )
}

function MapUnavailable({ onMove }: StoreMapProps) {
  return (
    <p className="border border-line bg-surface p-4">
      O mapa não carregou. {withoutMap(onMove !== undefined)}
    </p>
  )
}
