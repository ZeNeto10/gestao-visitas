interface Point {
  latitude: number
  longitude: number
}

const EARTH_RADIUS_METERS = 6_371_000
const toRadians = (degrees: number) => (degrees * Math.PI) / 180

/** Distância em linha reta, em metros, pela mesma fórmula (Haversine) com que a API confere o check-in. */
export function distanceInMeters(from: Point, to: Point): number {
  const latitudeSin = Math.sin(toRadians(to.latitude - from.latitude) / 2)
  const longitudeSin = Math.sin(toRadians(to.longitude - from.longitude) / 2)
  const a =
    latitudeSin ** 2 +
    Math.cos(toRadians(from.latitude)) * Math.cos(toRadians(to.latitude)) * longitudeSin ** 2
  return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1, Math.sqrt(a)))
}

/** Arredonda para cima, como a API: 100,2 m com raio de 100 m não pode aparecer como "100 m". */
export function formatMeters(meters: number): string {
  return `${Math.ceil(meters).toLocaleString('pt-BR')} m`
}
