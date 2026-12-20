package br.com.zeneto.api.shared.exception;

/**
 * Violação de regra de negócio ou de transição de estado.
 * Mapeada para {@code 422 Unprocessable Entity}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class BusinessRuleException extends DomainException {

    public BusinessRuleException(String message) {
        super(message);
    }

    /** Recusa causada por um campo da requisição. */
    public BusinessRuleException(String field, String message) {
        super(field, message);
    }
}
