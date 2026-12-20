package br.com.zeneto.api.shared.exception;

import java.time.Duration;

/**
 * Limite de requisições atingido. Mapeada para {@code 429 Too Many Requests}, com o header {@code Retry-After}.
 * A mensagem é exibida ao usuário e deve estar em português.
 */
public class TooManyRequestsException extends RuntimeException {

    private final Duration retryAfter;

    public TooManyRequestsException(String message, Duration retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
