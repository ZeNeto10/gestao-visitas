package br.com.zeneto.api.shared.web;

/**
 * Campo inválido listado na propriedade {@code errors} de um ProblemDetail de validação.
 */
public record FieldViolation(String field, String message) {
}
