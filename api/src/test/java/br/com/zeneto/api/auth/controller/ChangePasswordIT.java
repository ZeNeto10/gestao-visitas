package br.com.zeneto.api.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.DatabaseLocks;
import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** Troca da própria senha, com tokens reais. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class ChangePasswordIT {

    private static final String EMAIL = "maria@example.com";
    private static final String PASSWORD = "S3nh@Forte";
    private static final String NEW_PASSWORD = "N0va@Senha";
    private static final String WRONG_PASSWORD = "senha-errada-123";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    /** Próprio de cada teste: as falhas são contadas por IP e o contexto é compartilhado. */
    private final String ip = LoginClients.uniqueIp();
    private User user;
    private String token;

    @BeforeEach
    void setUp() {
        save(Role.PROMOTER);
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void shouldReplacePasswordForEveryRoleKeepingIssuedTokenValid(Role role, CapturedOutput output) {
        save(role);

        MvcTestResult result = change(PASSWORD, NEW_PASSWORD);

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();
        assertThat(login(PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login(NEW_PASSWORD)).hasStatusOk();
        // Trade-off aceito no ADR 0006: trocar a senha não encerra os tokens já emitidos
        assertThat(mvc.get().uri("/api/v1/stores").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatusOk();
        assertThat(output).contains("Senha alterada").doesNotContain(PASSWORD, NEW_PASSWORD, EMAIL);
    }

    @Test
    void shouldRejectWrongCurrentPasswordWithoutChangingAnything(CapturedOutput output) {
        assertBusinessRule(change(WRONG_PASSWORD, NEW_PASSWORD), "A senha atual está incorreta.");

        assertThat(login(PASSWORD)).hasStatusOk();
        assertThat(output).contains("Troca de senha recusada").doesNotContain(WRONG_PASSWORD, NEW_PASSWORD, EMAIL);
    }

    @Test
    void shouldRejectNewPasswordEqualToCurrentWithoutCountingAttempts() {
        for (int i = 0; i < 6; i++) {
            assertBusinessRule(change(PASSWORD, PASSWORD), "A nova senha deve ser diferente da atual.");
        }

        assertThat(change(PASSWORD, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
    }

    @Test
    void shouldShareAttemptLimitWithLogin() {
        for (int i = 0; i < 3; i++) {
            assertThat(login(WRONG_PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        }
        for (int i = 0; i < 2; i++) {
            assertThat(change(WRONG_PASSWORD, NEW_PASSWORD)).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        }

        for (MvcTestResult blocked : new MvcTestResult[] {change(PASSWORD, NEW_PASSWORD), login(PASSWORD)}) {
            assertThat(blocked).hasStatus(HttpStatus.TOO_MANY_REQUESTS).containsHeader(HttpHeaders.RETRY_AFTER);
            assertThat(blocked).bodyJson().extractingPath("$.detail")
                    .isEqualTo("Muitas tentativas. Aguarde e tente novamente.");
        }
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            S3nh@Forte | curta                                       | newPassword     | deve ter no mínimo 8 caracteres
            S3nh@Forte | '        '                                  | newPassword     | não deve estar em branco
            S3nh@Forte | çççççççççççççççççççççççççççççççççççççççç    | newPassword     | deve ter no máximo 72 bytes (caracteres acentuados ocupam mais de um byte)
            ''         | N0va@Senha                                  | currentPassword | não deve estar em branco
            """)
    void shouldReturnBadRequestWhenFieldIsInvalid(String current, String replacement, String field, String message) {
        MvcTestResult result = change(current, replacement);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
        assertThat(result).bodyJson().extractingPath("$.errors[*].message").asArray().containsExactly(message);
    }

    @Test
    void shouldRequireToken() {
        assertThat(mvc.patch().uri("/api/v1/auth/password").contentType(MediaType.APPLICATION_JSON)
                .content(body(PASSWORD, NEW_PASSWORD))).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldForbidUserDeactivatedAfterTokenWasIssued() {
        user.deactivate();
        userRepository.saveAndFlush(user);

        MvcTestResult result = change(PASSWORD, NEW_PASSWORD);

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Seu usuário não está mais ativo.");
    }

    /** As duas conferem a mesma senha atual; a que grava depois descobre que ela já mudou. */
    @Test
    void shouldKeepFirstPasswordWhenTwoChangesAreSimultaneous() {
        CompletableFuture<MvcTestResult> second = transactionTemplate.execute(_ -> {
            assertThat(change(PASSWORD, NEW_PASSWORD)).hasStatus(HttpStatus.NO_CONTENT);
            userRepository.flush();
            CompletableFuture<MvcTestResult> request =
                    CompletableFuture.supplyAsync(() -> change(PASSWORD, "0utra@Senha"));
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });

        assertBusinessRule(second.orTimeout(10, TimeUnit.SECONDS).join(), "A senha atual está incorreta.");
        assertThat(login(NEW_PASSWORD)).hasStatusOk();
    }

    @Test
    void shouldKeepPasswordResetByAdminWhenUserChangesItAtTheSameTime() {
        User admin = userRepository.saveAndFlush(User.create("Alice", "alice@example.com",
                passwordEncoder.encode(PASSWORD), Role.ADMIN, Instant.parse("2026-12-19T15:00:00Z")));

        CompletableFuture<MvcTestResult> change = transactionTemplate.execute(_ -> {
            assertThat(mvc.patch().uri("/api/v1/users/{id}/password", user.getId())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(admin).accessToken())
                    .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\": \"R3definida!\"}"))
                    .hasStatus(HttpStatus.NO_CONTENT);
            userRepository.flush();
            CompletableFuture<MvcTestResult> request =
                    CompletableFuture.supplyAsync(() -> change(PASSWORD, NEW_PASSWORD));
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });

        assertBusinessRule(change.orTimeout(10, TimeUnit.SECONDS).join(), "A senha atual está incorreta.");
        assertThat(login("R3definida!")).hasStatusOk();
    }

    private void save(Role role) {
        userRepository.deleteAllInBatch();
        user = userRepository.saveAndFlush(User.create("Maria", EMAIL, passwordEncoder.encode(PASSWORD), role,
                Instant.parse("2026-12-19T15:00:00Z")));
        token = tokenService.issue(user).accessToken();
    }

    private MvcTestResult change(String current, String replacement) {
        return mvc.patch().uri("/api/v1/auth/password").with(LoginClients.from(ip))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(current, replacement)).exchange();
    }

    private MvcTestResult login(String password) {
        return mvc.post().uri("/api/v1/auth/login").with(LoginClients.from(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(EMAIL, password)).exchange();
    }

    private static String body(String current, String replacement) {
        return "{\"currentPassword\": \"%s\", \"newPassword\": \"%s\"}".formatted(current, replacement);
    }

    private static void assertBusinessRule(MvcTestResult result, String detail) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(detail);
    }
}
