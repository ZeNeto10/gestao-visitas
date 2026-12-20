package br.com.zeneto.api.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.auth.dto.LoginRequest;
import br.com.zeneto.api.auth.dto.LoginResponse;
import br.com.zeneto.api.shared.exception.InvalidCredentialsException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String DUMMY_HASH = "{bcrypt}dummy";
    private static final String HASH = "{bcrypt}hash";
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
        authService = new AuthService(userRepository, passwordEncoder, tokenService);
    }

    @Test
    void shouldIssueTokenWhenCredentialsAreValid() {
        User user = user(true);
        LoginResponse expected = new LoginResponse("token", "Bearer", 3600);
        when(userRepository.findByEmail("maria@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("S3nh@Forte", HASH)).thenReturn(true);
        when(tokenService.issue(user)).thenReturn(expected);

        assertThat(authService.login(REQUEST)).isEqualTo(expected);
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

    private void assertLoginRejected() {
        assertThatThrownBy(() -> authService.login(REQUEST))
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
