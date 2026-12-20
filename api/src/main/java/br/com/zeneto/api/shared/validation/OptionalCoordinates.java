package br.com.zeneto.api.shared.validation;

/** Requisição com coordenadas opcionais, validadas em par por {@link CompleteCoordinates}. */
public interface OptionalCoordinates {

    Double latitude();

    Double longitude();
}
