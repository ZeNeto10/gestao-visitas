package br.com.zeneto.api.shared.exception;

/**
 * Usuário autenticado que não pode mais executar a ação (ex.: desativado depois da emissão do token).
 * Mapeada para {@code 403 Forbidden}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class ForbiddenActionException extends RuntimeException {

    public ForbiddenActionException(String message) {
        super(message);
    }
}
