package br.com.zeneto.api.visit.domain;

/** Posição informada no check-out, guardada só para auditoria; qualquer campo pode ser nulo. */
public record CheckOutLocation(Double latitude, Double longitude, Double accuracyMeters) {

    public static final CheckOutLocation UNKNOWN = new CheckOutLocation(null, null, null);
}
