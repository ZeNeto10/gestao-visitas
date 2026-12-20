package br.com.zeneto.api.shared.exception;

/**
 * Falha de login. Mapeada para {@code 401 Unauthorized}.
 * A mensagem é única de propósito: não revela se o e-mail existe nem se o usuário está inativo.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("E-mail ou senha inválidos.");
    }
}
