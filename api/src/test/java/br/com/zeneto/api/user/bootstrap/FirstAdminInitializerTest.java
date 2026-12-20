package br.com.zeneto.api.user.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.config.FirstAdminProperties;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.user.bootstrap.FirstAdminInitializer.FirstAdminException;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.user.service.UserService;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class FirstAdminInitializerTest {

    private static final String PASSWORD = "S3nh@Forte";

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService userService = mock(UserService.class);
    private final LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
    private final Locale originalLocale = Locale.getDefault();

    @BeforeEach
    void setUp() {
        // Como no container, em que a JVM não está em português
        Locale.setDefault(Locale.ENGLISH);
        validator.afterPropertiesSet();
    }

    @AfterEach
    void tearDown() {
        validator.close();
        Locale.setDefault(originalLocale);
    }

    @Test
    void shouldCreateAdminWhenThereIsNone() {
        when(userService.create(any())).thenReturn(new UserResponse(UUID.randomUUID(), "Ana", "ana@example.com",
                Role.ADMIN, true, Instant.parse("2026-12-19T15:00:00Z")));

        initialize("Ana", "ana@example.com", PASSWORD);

        verify(userService).create(new CreateUserRequest("Ana", "ana@example.com", PASSWORD, Role.ADMIN));
    }

    @Test
    void shouldIgnoreVariablesWhenAdminAlreadyExists() {
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(true);

        assertThatNoException().isThrownBy(() -> initialize(null, "invalido", ""));
        verifyNoInteractions(userService);
    }

    @Test
    void shouldFailListingEveryMissingVariableInPortuguese() {
        FirstAdminException exception = failure(null, "", "  ");

        assertThat(exception).hasMessage(FirstAdminInitializer.INVALID_VARIABLES
                + "\n  - ADMIN_EMAIL: não deve estar em branco"
                + "\n  - ADMIN_NAME: não deve estar em branco"
                + "\n  - ADMIN_PASSWORD: não deve estar em branco");
        verifyNoInteractions(userService);
    }

    @Test
    void shouldFailWithoutRevealingInvalidValues() {
        FirstAdminException exception = failure("Ana", "ana-sem-arroba", "curta1");

        assertThat(exception).hasMessageContaining("ADMIN_EMAIL: ")
                .hasMessageContaining("ADMIN_PASSWORD: deve ter no mínimo 8 caracteres")
                .hasMessageNotContaining("ADMIN_NAME")
                .hasMessageNotContaining("ana-sem-arroba")
                .hasMessageNotContaining("curta1");
    }

    @Test
    void shouldFailWhenEmailBelongsToUserWithAnotherRole() {
        when(userService.create(any())).thenThrow(new ConflictException("e-mail em uso"));

        assertThat(failure("Ana", "ana@example.com", PASSWORD)).hasMessage(FirstAdminInitializer.EMAIL_IN_USE);
    }

    @Test
    void shouldAcceptAdminCreatedByAnotherInstanceAtTheSameTime() {
        when(userRepository.existsByRole(Role.ADMIN)).thenReturn(false, true);
        when(userService.create(any())).thenThrow(new ConflictException("e-mail em uso"));

        assertThatNoException().isThrownBy(() -> initialize("Ana", "ana@example.com", PASSWORD));
    }

    @Test
    void shouldExplainHowToFixStartupFailure() {
        FailureAnalysis analysis = new FirstAdminFailureAnalyzer()
                .analyze(new IllegalStateException(failure(null, null, null)));

        assertThat(analysis.getDescription()).startsWith(FirstAdminInitializer.INVALID_VARIABLES);
        assertThat(analysis.getAction()).contains("ADMIN_NAME", "ADMIN_EMAIL", "ADMIN_PASSWORD");
    }

    private FirstAdminException failure(String name, String email, String password) {
        FirstAdminException exception =
                catchThrowableOfType(FirstAdminException.class, () -> initialize(name, email, password));
        assertThat(exception).isNotNull();
        return exception;
    }

    private void initialize(String name, String email, String password) {
        new FirstAdminInitializer(userRepository, userService, validator,
                new FirstAdminProperties(name, email, password)).afterSingletonsInstantiated();
    }
}
