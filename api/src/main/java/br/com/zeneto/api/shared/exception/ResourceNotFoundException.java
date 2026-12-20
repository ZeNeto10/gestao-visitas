package br.com.zeneto.api.shared.exception;

/**
 * Recurso solicitado não existe. Mapeada para {@code 404 Not Found}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class ResourceNotFoundException extends DomainException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    /** Recusa causada por um campo da requisição. */
    public ResourceNotFoundException(String field, String message) {
        super(field, message);
    }
}
