package br.com.zeneto.api.auth.service;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.auth.dto.ChangePasswordRequest;
import br.com.zeneto.api.config.LoginRateLimitProperties;
import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.user.service.UserService;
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
class PasswordServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final String IP = "203.0.113.7";
    private static final String HASH = "{bcrypt}atual";
    private static final String NEW_HASH = "{bcrypt}nova";
    private static final ChangePasswordRequest CORRECT = new ChangePasswordRequest("S3nh@Forte", "N0va@Senha");
    private static final ChangePasswordRequest WRONG = new ChangePasswordRequest("errada", "N0va@Senha");
    private static final ChangePasswordRequest SAME = new ChangePasswordRequest("S3nh@Forte", "S3nh@Forte");

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserService userService;

    @Mock
    private PasswordEncoder passwordEncoder;

    private PasswordService passwordService;
    private User user;

    @BeforeEach
    void setUp() {
        user = User.create("Maria", "maria@example.com", HASH, Role.PROMOTER, Instant.parse("2026-12-19T15:00:00Z"));
        ReflectionTestUtils.setField(user, "id", USER_ID);
        lenient().when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        lenient().when(passwordEncoder.matches("S3nh@Forte", HASH)).thenReturn(true);
        lenient().when(passwordEncoder.encode("N0va@Senha")).thenReturn(NEW_HASH);
        passwordService = new PasswordService(userRepository, userService, passwordEncoder, new LoginRateLimiter(
                new LoginRateLimitProperties(5, 30, Duration.ofMinutes(15)), Clock.systemUTC()));
    }

    @Test
    void shouldReplacePasswordAndForgetFailuresWhenCurrentPasswordIsCorrect() {
        when(userService.replacePassword(USER_ID, HASH, NEW_HASH)).thenReturn(true);
        failTimes(4);

        assertThatNoException().isThrownBy(() -> change(CORRECT));

        failTimes(5);
        assertBlocked();
    }

    @Test
    void shouldBlockAfterFiveWrongPasswordsWithoutVerifyingTheNext() {
        failTimes(5);

        assertBlocked();
        verify(passwordEncoder, times(5)).matches(any(), any());
        verifyNoInteractions(userService);
    }

    @Test
    void shouldRejectSamePasswordWithoutCountingNorForgettingFailures() {
        failTimes(4);
        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> change(SAME)).isInstanceOf(BusinessRuleException.class)
                    .hasMessage("A nova senha deve ser diferente da atual.");
        }

        failTimes(1);
        assertBlocked();
        verifyNoInteractions(userService);
    }

    @Test
    void shouldReportWrongPasswordFirstWhenBothAreEqualButIncorrect() {
        assertThatThrownBy(() -> change(new ChangePasswordRequest("N0va@Senha", "N0va@Senha")))
                .hasMessage(PasswordService.WRONG_CURRENT_PASSWORD);
    }

    @Test
    void shouldTreatPasswordChangedDuringVerificationAsWrong() {
        when(userService.replacePassword(USER_ID, HASH, NEW_HASH)).thenReturn(false);

        assertWrongPassword(CORRECT);
    }

    @Test
    void shouldNotCountAttemptWhenDatabaseFails() {
        when(userService.replacePassword(USER_ID, HASH, NEW_HASH)).thenThrow(new QueryTimeoutException("lento"));

        for (int i = 0; i < 6; i++) {
            assertThatThrownBy(() -> change(CORRECT)).isInstanceOf(QueryTimeoutException.class);
        }
    }

    @Test
    void shouldRejectInactiveOrMissingUserWithoutVerifyingPassword() {
        user.deactivate();
        assertForbidden();

        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());
        assertForbidden();
        verify(passwordEncoder, never()).matches(any(), any());
    }

    private void change(ChangePasswordRequest request) {
        passwordService.change(USER_ID, request, IP);
    }

    private void failTimes(int attempts) {
        for (int i = 0; i < attempts; i++) {
            assertWrongPassword(WRONG);
        }
    }

    private void assertWrongPassword(ChangePasswordRequest request) {
        assertThatThrownBy(() -> change(request)).isInstanceOf(BusinessRuleException.class)
                .hasMessage(PasswordService.WRONG_CURRENT_PASSWORD);
    }

    private void assertBlocked() {
        assertThatThrownBy(() -> change(CORRECT)).isInstanceOf(TooManyRequestsException.class);
    }

    private void assertForbidden() {
        assertThatThrownBy(() -> change(CORRECT)).isInstanceOf(ForbiddenActionException.class)
                .hasMessage(UserService.NOT_ACTIVE_USER);
    }
}
