package br.com.zeneto.api.shared.exception;

/**
 * Recurso solicitado não existe. Mapeada para {@code 404 Not Found}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
