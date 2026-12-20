import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import { useEffect, useEffectEvent, useRef, useState } from 'react'
import { withoutMap } from '@/features/stores/withoutMap'

export interface Position {
  latitude: number
  longitude: number
}

export interface StoreMapProps {
  position: Position | null
  /** Nulo quando o raio ainda não é conhecido ou é inválido: o mapa mostra só o pino. */
  radiusMeters: number | null
  /** Sem ele, o mapa é só para ver. */
  onMove?: (position: Position) => void
  /** Onde o check-in foi feito. */
  checkIn?: Position | null
}

const BRAZIL: L.LatLngTuple = [-14.2, -51.9]
const COUNTRY_ZOOM = 4
/** Abaixo disso, o círculo do raio fica pequeno demais para se ver. */
const MIN_USEFUL_ZOOM = 13
const MAX_ZOOM = 19
/** Espera a digitação terminar antes de mover o mapa, para não baixar imagens de lugares de passagem. */
const VIEW_DELAY = 400

// O mesmo pino da marca
const pin = L.divIcon({
  className: '',
  iconSize: [32, 32],
  iconAnchor: [16, 31],
  html: `<svg viewBox="0 0 32 32" aria-hidden="true" class="size-8 drop-shadow-sm">
    <path class="fill-brand stroke-white" d="M16 1.5C9.1 1.5 4 6.6 4 13.2 4 21 12 27 16 31c4-4 12-10 12-17.8C28 6.6 22.9 1.5 16 1.5z"/>
    <circle class="fill-white" cx="16" cy="13" r="4"/>
  </svg>`,
})

/**
 * Mapa com o pino da loja e o círculo do raio de check-in.
 *
 * É um apoio visual: tudo que se faz ou se vê nele também está nos campos ou no texto da tela.
 */
export default function StoreMap({ position, radiusMeters, onMove, checkIn }: StoreMapProps) {
  const container = useRef<HTMLDivElement>(null)
  const [map, setMap] = useState<L.Map | null>(null)
  const [failed, setFailed] = useState(false)
  const marker = useRef<L.Marker | null>(null)
  /** A posição acabou de ser escolhida no próprio mapa: a vista fica onde está. */
  const chosenHere = useRef(false)
  const viewed = useRef(false)

  const editable = onMove !== undefined

  const moveTo = useEffectEvent((point: L.LatLng) => {
    if (!onMove) {
      return
    }
    const { lat, lng } = point.wrap()
    // Seis casas decimais são cerca de 10 cm
    chosenHere.current = true
    onMove({ latitude: Number(lat.toFixed(6)), longitude: Number(lng.toFixed(6)) })
  })

  useEffect(() => {
    if (!container.current) {
      return undefined
    }
    // Sem zoom pela roda do mouse, que atrapalharia rolar a página
    const created = L.map(container.current, { zoomControl: false, scrollWheelZoom: false })
    created.setView(BRAZIL, COUNTRY_ZOOM)
    created.attributionControl.setPrefix('<a href="https://leafletjs.com">Leaflet</a>')
    L.control.zoom({ zoomInTitle: 'Aproximar', zoomOutTitle: 'Afastar' }).addTo(created)
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: MAX_ZOOM,
      attribution:
        '© <a href="https://www.openstreetmap.org/copyright">colaboradores do OpenStreetMap</a>',
    })
      .on('tileerror', () => {
        setFailed(true)
      })
      .on('tileload', () => {
        setFailed(false)
      })
      .addTo(created)
    created.on('click', (event) => {
      moveTo(event.latlng)
    })
    setMap(created)
    return () => {
      created.remove()
      marker.current = null
      setMap(null)
    }
  }, [])

  const { latitude, longitude } = position ?? {}
  const { latitude: checkInLatitude, longitude: checkInLongitude } = checkIn ?? {}

  useEffect(() => {
    if (!map || latitude === undefined || longitude === undefined) {
      marker.current?.remove()
      marker.current = null
      return
    }
    const point = L.latLng(latitude, longitude)
    if (marker.current) {
      marker.current.setLatLng(point)
      return
    }
    // Fora da ordem do Tab: pelo teclado, a posição muda nos campos
    marker.current = L.marker(point, {
      icon: pin,
      draggable: editable,
      interactive: editable,
      keyboard: false,
    })
      .on('drag', (event) => {
        moveTo((event as L.LeafletMouseEvent).latlng)
      })
      .addTo(map)
  }, [map, latitude, longitude, editable])

  useEffect(() => {
    if (!map || latitude === undefined || longitude === undefined || radiusMeters === null) {
      return undefined
    }
    const circle = L.circle([latitude, longitude], {
      radius: radiusMeters,
      interactive: false,
      className: 'fill-brand stroke-brand',
    }).addTo(map)
    return () => {
      circle.remove()
    }
  }, [map, latitude, longitude, radiusMeters])

  useEffect(() => {
    if (!map || checkInLatitude === undefined || checkInLongitude === undefined) {
      return undefined
    }
    const dot = L.circleMarker([checkInLatitude, checkInLongitude], {
      radius: 7,
      weight: 2,
      fillOpacity: 1,
      interactive: false,
      className: 'fill-ink stroke-white',
    }).addTo(map)
    return () => {
      dot.remove()
    }
  }, [map, checkInLatitude, checkInLongitude])

  useEffect(() => {
    if (!map || latitude === undefined || longitude === undefined) {
      return undefined
    }
    const movedHere = chosenHere.current
    chosenHere.current = false
    if (movedHere) {
      return undefined
    }
    const area = L.latLng(latitude, longitude).toBounds(2.4 * (radiusMeters ?? 100))
    if (checkInLatitude !== undefined && checkInLongitude !== undefined) {
      area.extend([checkInLatitude, checkInLongitude])
    }
    const adjust = () => {
      if (map.getZoom() < MIN_USEFUL_ZOOM || !map.getBounds().contains(area)) {
        map.fitBounds(area, { animate: false, maxZoom: 17 })
      }
    }
    if (!viewed.current) {
      viewed.current = true
      adjust()
      return undefined
    }
    const timer = setTimeout(adjust, VIEW_DELAY)
    return () => {
      clearTimeout(timer)
    }
  }, [map, latitude, longitude, radiusMeters, checkInLatitude, checkInLongitude])

  return (
    <>
      {/* isolate: os controles do Leaflet não podem passar por cima do aviso de sessão */}
      <div className="isolate border border-line">
        <div
          ref={container}
          role="region"
          aria-label="Mapa da loja"
          style={{ font: 'inherit' }}
          className="h-72 bg-canvas md:h-96"
        />
      </div>
      {failed && (
        <p role="status" className="mt-2 text-danger">
          O mapa não carregou por completo. {withoutMap(editable)}
        </p>
      )}
    </>
  )
}
