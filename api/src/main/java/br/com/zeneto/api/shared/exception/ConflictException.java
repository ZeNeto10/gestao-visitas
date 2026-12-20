package br.com.zeneto.api.shared.exception;

/**
 * Conflito com o estado atual do recurso (ex.: e-mail já cadastrado).
 * Mapeada para {@code 409 Conflict}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class ConflictException extends DomainException {

    public ConflictException(String message) {
        super(message);
    }

    /** Recusa causada por um campo da requisição. */
    public ConflictException(String field, String message) {
        super(field, message);
    }
}
