package br.com.zeneto.api.shared.exception;

/**
 * Conflito com o estado atual do recurso (ex.: e-mail já cadastrado).
 * Mapeada para {@code 409 Conflict}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
