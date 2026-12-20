package br.com.zeneto.api.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.config.LoginRateLimitProperties;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LoginRateLimiterTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final Duration WINDOW = Duration.ofMinutes(15);
    private static final String EMAIL = "maria@example.com";
    private static final String IP = "203.0.113.7";

    private final Clock clock = mock(Clock.class);
    private final LoginRateLimiter limiter = new LoginRateLimiter(new LoginRateLimitProperties(5, 30, WINDOW), clock);

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void shouldBlockSixthFailureOfSameEmailAndIpUntilWindowEnds() {
        fail(EMAIL, IP, 5);

        when(clock.instant()).thenReturn(NOW.plusSeconds(60));
        assertThat(blocked(EMAIL, IP).getRetryAfter()).isEqualTo(Duration.ofMinutes(14));

        when(clock.instant()).thenReturn(NOW.plus(WINDOW).minusMillis(1));
        assertThat(blocked(EMAIL, IP).getRetryAfter()).isEqualTo(Duration.ofMillis(1));

        when(clock.instant()).thenReturn(NOW.plus(WINDOW));
        fail(EMAIL, IP, 5);
        blocked(EMAIL, IP);
    }

    @Test
    void shouldNotAffectOtherEmailsNorOtherIpsWhenOnePairIsBlocked() {
        fail(EMAIL, IP, 5);
        blocked(EMAIL, IP);

        fail("outro@example.com", IP, 5);
        fail(EMAIL, "203.0.113.8", 5);
    }

    @Test
    void shouldBlockIpAfterThirtyFailuresInDifferentEmails() {
        for (int i = 1; i <= 30; i++) {
            fail("pessoa" + i + "@example.com", IP, 1);
        }

        blocked("mais-uma@example.com", IP);
        fail("mais-uma@example.com", "203.0.113.8", 1);
    }

    @Test
    void shouldNotCountBlockedAttemptsAgainstIp() {
        fail(EMAIL, IP, 5);
        for (int i = 1; i <= 100; i++) {
            blocked(EMAIL, IP);
        }

        for (int i = 1; i <= 25; i++) {
            fail("pessoa" + i + "@example.com", IP, 1);
        }
        blocked("mais-uma@example.com", IP);
    }

    @Test
    void shouldResetOnlyThePairAfterSuccessfulLogin() {
        fail("outro@example.com", IP, 5);
        fail(EMAIL, IP, 4);
        limiter.reserve(EMAIL, IP);
        limiter.reset(EMAIL, IP);

        fail(EMAIL, IP, 5);
        blocked(EMAIL, IP);
        blocked("outro@example.com", IP);
        // 5 + 4 + 5 falhas somadas no IP: o login correto não apagou nenhuma
        for (int i = 1; i <= 16; i++) {
            fail("pessoa" + i + "@example.com", IP, 1);
        }
        blocked("mais-uma@example.com", IP);
    }

    @Test
    void shouldNotCountReleasedAttempts() {
        for (int i = 1; i <= 100; i++) {
            limiter.reserve(EMAIL, IP);
            limiter.release(EMAIL, IP);
        }

        fail(EMAIL, IP, 5);
        blocked(EMAIL, IP);
    }

    @Test
    void shouldTreatIpv6NetworkAsSingleClient() {
        fail(EMAIL, "2001:db8:1:2::1", 3);
        fail(EMAIL, "2001:db8:1:2:ffff::9", 2);

        blocked(EMAIL, "2001:db8:1:2:abcd::5");
        fail(EMAIL, "2001:db8:1:3::1", 5);
    }

    @ParameterizedTest
    @ValueSource(strings = {"203.0.113.7:54321", "desconhecido"})
    void shouldStillLimitWhenProxySendsUnexpectedAddress(String address) {
        fail(EMAIL, address, 5);

        blocked(EMAIL, address);
    }

    @Test
    void shouldNotExceedLimitWithSimultaneousAttempts() throws Exception {
        AtomicInteger accepted = new AtomicInteger();
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 500; i++) {
                executor.submit(() -> {
                    start.await();
                    limiter.reserve(EMAIL, IP);
                    return accepted.incrementAndGet();
                });
            }
            start.countDown();
        }

        assertThat(accepted).hasValue(5);
    }

    private void fail(String email, String ip, int times) {
        for (int i = 1; i <= times; i++) {
            assertThatNoException().isThrownBy(() -> limiter.reserve(email, ip));
        }
    }

    private TooManyRequestsException blocked(String email, String ip) {
        TooManyRequestsException exception =
                catchThrowableOfType(TooManyRequestsException.class, () -> limiter.reserve(email, ip));
        assertThat(exception).isNotNull().hasMessage(LoginRateLimiter.TOO_MANY_ATTEMPTS);
        return exception;
    }
}
