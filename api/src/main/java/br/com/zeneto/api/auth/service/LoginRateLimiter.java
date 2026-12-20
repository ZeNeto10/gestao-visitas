package br.com.zeneto.api.auth.service;

import br.com.zeneto.api.config.LoginRateLimitProperties;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import org.springframework.stereotype.Component;

/**
 * Limita senhas incorretas por e-mail + IP e por IP, em memória, somando o login e a troca de senha (ADR 0010).
 *
 * <p>Cada tentativa é reservada antes de verificar a senha e devolvida se a senha conferir. Contar só depois da
 * verificação deixaria passar um lote de tentativas simultâneas.
 */
@Component
class LoginRateLimiter {

    static final String TOO_MANY_ATTEMPTS = "Muitas tentativas. Aguarde e tente novamente.";

    /** Teto de memória; acima dele, o Caffeine descarta contagens pouco usadas. */
    private static final int MAX_TRACKED_KEYS = 100_000;
    private static final int IPV6_NETWORK_BYTES = 8;

    private final LoginRateLimitProperties properties;
    private final Clock clock;
    private final Cache<EmailAndIp, Window> failuresByEmailAndIp;
    private final Cache<String, Window> failuresByIp;

    LoginRateLimiter(LoginRateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.failuresByEmailAndIp = newCache(properties.window());
        this.failuresByIp = newCache(properties.window());
    }

    /**
     * Reserva uma tentativa, que conta como falha enquanto não for devolvida.
     *
     * @param email e-mail normalizado, exista ou não
     * @throws TooManyRequestsException se um dos limites já foi atingido; a tentativa recusada não é contada
     */
    void reserve(String email, String ip) {
        String source = source(ip);
        reserve(failuresByIp, source, properties.maxFailuresPerIp());
        try {
            reserve(failuresByEmailAndIp, new EmailAndIp(email, source), properties.maxFailuresPerEmailAndIp());
        } catch (TooManyRequestsException ex) {
            release(failuresByIp, source);
            throw ex;
        }
    }

    /** Senha correta: zera o par e-mail + IP. As outras falhas do IP continuam contando. */
    void reset(String email, String ip) {
        String source = source(ip);
        failuresByEmailAndIp.invalidate(new EmailAndIp(email, source));
        release(failuresByIp, source);
    }

    /** Devolve a tentativa que não chegou a um resultado, como em uma falha do banco. */
    void release(String email, String ip) {
        String source = source(ip);
        release(failuresByEmailAndIp, new EmailAndIp(email, source));
        release(failuresByIp, source);
    }

    private <K> void reserve(Cache<K, Window> cache, K key, int limit) {
        Instant now = clock.instant();
        // compute é atômico por chave; se lançar exceção, a contagem não muda
        cache.asMap().compute(key, (_, current) -> {
            if (current == null || !now.isBefore(current.endsAt())) {
                return new Window(1, now.plus(properties.window()));
            }
            if (current.failures() >= limit) {
                throw new TooManyRequestsException(TOO_MANY_ATTEMPTS, Duration.between(now, current.endsAt()));
            }
            return new Window(current.failures() + 1, current.endsAt());
        });
    }

    private static <K> void release(Cache<K, Window> cache, K key) {
        cache.asMap().computeIfPresent(key, (_, current) ->
                current.failures() == 1 ? null : new Window(current.failures() - 1, current.endsAt()));
    }

    /** A expiração só libera memória: a última escrita nunca é anterior ao início da janela, controlada pelo Clock. */
    private static <K> Cache<K, Window> newCache(Duration window) {
        return Caffeine.newBuilder().maximumSize(MAX_TRACKED_KEYS).expireAfterWrite(window).build();
    }

    /** Em IPv6, a rede /64: um único cliente costuma receber todos os endereços dela e poderia trocá-los à vontade. */
    private static String source(String ip) {
        try {
            return InetAddress.ofLiteral(ip) instanceof Inet6Address address
                    ? HexFormat.of().formatHex(Arrays.copyOf(address.getAddress(), IPV6_NETWORK_BYTES))
                    : ip;
        } catch (IllegalArgumentException _) {
            // Formato inesperado vindo de um proxy (ex.: com porta): limita pelo texto, sem impedir o login
            return ip;
        }
    }

    private record EmailAndIp(String email, String source) {
    }

    private record Window(int failures, Instant endsAt) {
    }
}
