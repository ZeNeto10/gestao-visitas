package br.com.zeneto.api.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class AuthControllerIT {

    private static final String EMAIL = "maria@example.com";
    private static final String PASSWORD = "S3nh@Forte";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    /** Próprio de cada teste: as falhas de login são contadas por IP e o contexto é compartilhado. */
    private final String ip = LoginClients.uniqueIp();
    private User user;

    @BeforeEach
    void setUp() {
        userRepository.deleteAllInBatch();
        user = userRepository.saveAndFlush(User.create("Maria", EMAIL, passwordEncoder.encode(PASSWORD),
                Role.SUPERVISOR, Instant.parse("2026-12-19T15:00:00Z")));
    }

    @Test
    void shouldReturnSignedTokenWithUserClaimsWhenCredentialsAreValid() throws Exception {
        MvcTestResult result = login("Maria@Example.com", PASSWORD);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.tokenType").isEqualTo("Bearer");
        assertThat(result).bodyJson().extractingPath("$.expiresIn").isEqualTo(3600);
        Jwt jwt = jwtDecoder.decode(accessToken(result));
        assertThat(jwt.getHeaders()).containsEntry("alg", "RS256");
        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo(EMAIL);
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("SUPERVISOR");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
    }

    @Test
    void shouldAcceptIssuedTokenOnProtectedRoute() throws Exception {
        String token = accessToken(login(EMAIL, PASSWORD));

        // Rota protegida e inexistente: 404 prova que a autenticação passou, sem depender do RBAC
        assertThat(mvc.get().uri("/api/v1/unknown").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldReturnSameUnauthorizedBodyForUnknownEmailWrongPasswordAndInactiveUser() throws Exception {
        MvcTestResult unknownEmail = login("ninguem@example.com", PASSWORD);
        MvcTestResult wrongPassword = login(EMAIL, "outra-senha");
        deactivateUser();
        MvcTestResult inactiveUser = login(EMAIL, PASSWORD);

        assertThat(unknownEmail).hasStatus(HttpStatus.UNAUTHORIZED)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(unknownEmail).bodyJson().extractingPath("$.type")
                .isEqualTo("urn:gestao-visitas:problem:invalid-credentials");
        assertThat(unknownEmail).bodyJson().extractingPath("$.detail").isEqualTo("E-mail ou senha inválidos.");
        assertThat(wrongPassword).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(inactiveUser).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(bodyWithoutTimestamp(wrongPassword)).isEqualTo(bodyWithoutTimestamp(unknownEmail));
        assertThat(bodyWithoutTimestamp(inactiveUser)).isEqualTo(bodyWithoutTimestamp(unknownEmail));
    }

    @Test
    void shouldReturnBadRequestListingInvalidFields() {
        MvcTestResult malformedEmail = login("invalido", PASSWORD);
        MvcTestResult emptyFields = login("", "");

        assertThat(malformedEmail).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(malformedEmail).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("email");
        assertThat(emptyFields).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(emptyFields).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("email", "password");
    }

    @Test
    void shouldLogAuthenticationFailureWithoutSensitiveData(CapturedOutput output) throws Exception {
        MvcTestResult result = login(EMAIL, "senha-errada-123");

        assertThat(output).contains("Falha de autenticação")
                .doesNotContain("senha-errada-123")
                .doesNotContain(EMAIL);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("senha-errada-123");
    }

    /** Em transação explícita: o pool usa {@code auto-commit=false} e descartaria o UPDATE avulso. */
    private void deactivateUser() {
        transactionTemplate.executeWithoutResult(_ ->
                jdbcTemplate.update("UPDATE users SET active = FALSE WHERE id = ?", user.getId()));
    }

    private MvcTestResult login(String email, String password) {
        return mvc.post().uri("/api/v1/auth/login")
                .with(LoginClients.from(ip))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password))
                .exchange();
    }

    private static String accessToken(MvcTestResult result) throws UnsupportedEncodingException {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
    }

    private static String bodyWithoutTimestamp(MvcTestResult result) throws UnsupportedEncodingException {
        return result.getResponse().getContentAsString().replaceAll("\"timestamp\":\"[^\"]+\"", "");
    }
}
