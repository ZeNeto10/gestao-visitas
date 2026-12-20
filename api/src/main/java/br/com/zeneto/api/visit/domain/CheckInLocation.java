package br.com.zeneto.api.visit.domain;

/**
 * Posição informada pelo aparelho no check-in, em graus decimais (WGS 84).
 *
 * @param accuracyMeters precisão estimada pelo GPS; opcional, guardada só para auditoria
 */
public record CheckInLocation(double latitude, double longitude, Double accuracyMeters) {

    private static final double EARTH_RADIUS_METERS = 6_371_000;

    /** Distância em linha reta sobre a superfície da Terra, pela fórmula de Haversine. */
    public double distanceInMetersTo(double otherLatitude, double otherLongitude) {
        double latitudeSin = Math.sin(Math.toRadians(otherLatitude - latitude) / 2);
        double longitudeSin = Math.sin(Math.toRadians(otherLongitude - longitude) / 2);
        double a = latitudeSin * latitudeSin
                + Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(otherLatitude))
                * longitudeSin * longitudeSin;
        // Em pontos opostos do globo, o arredondamento pode passar de 1, e asin devolveria NaN
        return 2 * EARTH_RADIUS_METERS * Math.asin(Math.min(1, Math.sqrt(a)));
    }
}
