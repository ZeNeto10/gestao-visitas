package br.com.zeneto.api.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.auth.dto.LoginRequest;
import br.com.zeneto.api.auth.dto.LoginResponse;
import br.com.zeneto.api.config.LoginRateLimitProperties;
import br.com.zeneto.api.shared.exception.InvalidCredentialsException;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String DUMMY_HASH = "{bcrypt}dummy";
    private static final String HASH = "{bcrypt}hash";
    private static final String IP = "203.0.113.7";
    private static final LoginRequest REQUEST = new LoginRequest("Maria@Example.com", "S3nh@Forte");

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenService tokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        when(passwordEncoder.encode(anyString())).thenReturn(DUMMY_HASH);
        authService = new AuthService(userRepository, passwordEncoder, tokenService, new LoginRateLimiter(
                new LoginRateLimitProperties(5, 30, Duration.ofMinutes(15)), Clock.systemUTC()));
    }

    @Test
    void shouldIssueTokenWhenCredentialsAreValid() {
        User user = user(true);
        LoginResponse expected = new LoginResponse("token", "Bearer", 3600);
        when(userRepository.findByEmail("maria@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("S3nh@Forte", HASH)).thenReturn(true);
        when(tokenService.issue(user)).thenReturn(expected);

        assertThat(authService.login(REQUEST, IP)).isEqualTo(expected);
    }

    @Test
    void shouldCompareAgainstDummyHashWhenEmailDoesNotExist() {
        when(userRepository.findByEmail(any())).thenReturn(Optional.empty());

        assertLoginRejected();
        verify(passwordEncoder).matches("S3nh@Forte", DUMMY_HASH);
    }

    @Test
    void shouldRejectLoginWhenPasswordIsWrong() {
        when(userRepository.findByEmail(any())).thenReturn(Optional.of(user(true)));
        when(passwordEncoder.matches("S3nh@Forte", HASH)).thenReturn(false);

        assertLoginRejected();
    }

    @Test
    void shouldRejectLoginWhenUserIsInactiveEvenWithCorrectPassword() {
        when(userRepository.findByEmail(any())).thenReturn(Optional.of(user(false)));
        when(passwordEncoder.matches("S3nh@Forte", HASH)).thenReturn(true);

        assertLoginRejected();
    }

    @Test
    void shouldNotQueryUserNorVerifyPasswordWhenAttemptIsBlocked() {
        when(userRepository.findByEmail(any())).thenReturn(Optional.of(user(true)));
        failFiveTimes();

        assertThatThrownBy(() -> authService.login(REQUEST, IP))
                .isInstanceOf(TooManyRequestsException.class)
                .hasMessage(LoginRateLimiter.TOO_MANY_ATTEMPTS);
        verify(userRepository, times(5)).findByEmail(any());
        verify(passwordEncoder, times(5)).matches(any(), any());
    }

    @Test
    void shouldForgetFailuresOfEmailAfterSuccessfulLogin() {
        when(userRepository.findByEmail(any())).thenReturn(Optional.of(user(true)));
        when(passwordEncoder.matches("S3nh@Forte", HASH))
                .thenReturn(false, false, false, false, true, false);

        for (int attempt = 1; attempt <= 4; attempt++) {
            assertLoginRejected();
        }
        authService.login(REQUEST, IP);

        failFiveTimes();
    }

    @Test
    void shouldNotCountAttemptInterruptedByUnexpectedError() {
        when(userRepository.findByEmail(any())).thenThrow(new QueryTimeoutException("banco indisponível"));

        for (int attempt = 1; attempt <= 10; attempt++) {
            assertThatThrownBy(() -> authService.login(REQUEST, IP)).isInstanceOf(QueryTimeoutException.class);
        }
    }

    private void failFiveTimes() {
        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThatThrownBy(() -> authService.login(REQUEST, IP)).isInstanceOf(InvalidCredentialsException.class);
        }
    }

    private void assertLoginRejected() {
        assertThatThrownBy(() -> authService.login(REQUEST, IP))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("E-mail ou senha inválidos.");
        verifyNoInteractions(tokenService);
    }

    private static User user(boolean active) {
        User user = User.create("Maria", "maria@example.com", HASH, Role.PROMOTER,
                Instant.parse("2026-12-19T15:00:00Z"));
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(user, "active", active);
        return user;
    }
}
