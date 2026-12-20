package br.com.zeneto.api.shared.web;

/**
 * Campo inválido ou recusado, listado na propriedade {@code errors} de um ProblemDetail.
 */
public record FieldViolation(String field, String message) {
}
