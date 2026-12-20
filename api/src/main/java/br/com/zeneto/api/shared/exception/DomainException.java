package br.com.zeneto.api.shared.exception;

import java.util.Optional;

/**
 * Recusa de uma operação pelo domínio. A mensagem é exibida ao usuário e deve estar em português.
 *
 * <p>Quando a causa é um campo da requisição, o campo acompanha a mensagem, para o cliente mostrá-la no lugar certo.
 */
public abstract class DomainException extends RuntimeException {

    private final String field;

    protected DomainException(String message) {
        this(null, message);
    }

    /**
     * @param field nome do campo na requisição, ou {@code null} se a recusa não vem de um campo
     */
    protected DomainException(String field, String message) {
        super(message);
        this.field = field;
    }

    public Optional<String> getField() {
        return Optional.ofNullable(field);
    }
}
