package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import java.net.URI;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** RBAC com tokens reais, assinados e validados como em produção. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class SecurityConfigIT {

    private static final String USERS = "/api/v1/users";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldAllowAdminToAccessUsers() {
        assertThat(getUsers(tokenFor(Role.ADMIN))).hasStatusOk();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"SUPERVISOR", "PROMOTER"})
    void shouldReturnForbiddenProblemWhenRoleCannotAccessUsers(Role role) {
        MvcTestResult result = getUsers(tokenFor(role));

        assertProblem(result, HttpStatus.FORBIDDEN, "access-denied",
                "Você não tem permissão para acessar este recurso.");
    }

    @Test
    void shouldForbidPromoterFromCreatingAnAdmin() {
        MvcTestResult result = mvc.post().uri(USERS)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenFor(Role.PROMOTER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Invasor", "email": "invasor@example.com", "password": "S3nh@Forte", "role": "ADMIN"}""")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(userRepository.existsByEmail("invasor@example.com")).isFalse();
    }

    @Test
    void shouldLogDeniedAccessWithoutExposingToken(CapturedOutput output) {
        String token = tokenFor(Role.PROMOTER);

        getUsers(token);

        assertThat(output).contains("Acesso negado").doesNotContain(token);
    }

    @Test
    void shouldReturnUnauthorizedProblemWhenTokenIsMissing() {
        MvcTestResult result = mvc.get().uri(USERS).exchange();

        assertUnauthenticated(result);
    }

    @Test
    void shouldReturnUnauthorizedProblemWhenTokenIsExpired() {
        Instant now = Instant.now();

        assertUnauthenticated(getUsers(
                adminToken(jwtEncoder, now.minus(2, ChronoUnit.HOURS), now.minus(1, ChronoUnit.HOURS))));
    }

    @Test
    void shouldReturnUnauthorizedProblemWhenSignatureIsInvalid() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair otherKeys = generator.generateKeyPair();
        JwtEncoder otherEncoder = NimbusJwtEncoder
                .withKeyPair((RSAPublicKey) otherKeys.getPublic(), (RSAPrivateKey) otherKeys.getPrivate())
                .build();
        Instant now = Instant.now();

        assertUnauthenticated(getUsers(adminToken(otherEncoder, now, now.plus(1, ChronoUnit.HOURS))));
    }

    @Test
    void shouldReturnUnauthorizedProblemWhenTokenIsUnsignedOrMalformed() {
        Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
        String unsigned = base64.encodeToString("{\"alg\":\"none\"}".getBytes()) + "."
                + base64.encodeToString("{\"sub\":\"1\",\"roles\":[\"ADMIN\"]}".getBytes()) + ".";

        assertUnauthenticated(getUsers(unsigned));
        assertUnauthenticated(getUsers("abc"));
    }

    @Test
    void shouldReturnBadRequestProblemWhenUrlIsRejectedByFirewall() {
        MvcTestResult result = mvc.get().uri(URI.create("http://localhost//api/v1/users")).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("A URL da requisição é inválida.");
        assertThat(result).bodyJson().extractingPath("$.instance").isEqualTo("//api/v1/users");
    }

    @Test
    void shouldKeepOriginalStatusOnInternalErrorDispatchButProtectDirectAccess() {
        assertThat(mvc.get().uri("/error").with(request -> {
            request.setDispatcherType(DispatcherType.ERROR);
            request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, 503);
            return request;
        })).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(mvc.get().uri("/error")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldNotPublishOAuthResourceMetadata() {
        assertThat(mvc.get().uri("/.well-known/oauth-protected-resource")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldAllowNewLoginWhenRequestCarriesExpiredToken() {
        userRepository.saveAndFlush(User.create("Maria", "maria@example.com", passwordEncoder.encode("S3nh@Forte"),
                Role.PROMOTER, Instant.now()));
        Instant now = Instant.now();
        String expired = adminToken(jwtEncoder, now.minus(2, ChronoUnit.HOURS), now.minus(1, ChronoUnit.HOURS));

        assertThat(mvc.post().uri("/api/v1/auth/login")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"maria@example.com\", \"password\": \"S3nh@Forte\"}"))
                .hasStatusOk();
    }

    private MvcTestResult getUsers(String token) {
        return mvc.get().uri(USERS).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private String tokenFor(Role role) {
        User user = userRepository.saveAndFlush(
                User.create("Pessoa", role.name() + "@example.com", "{bcrypt}hash", role, Instant.now()));
        return tokenService.issue(user).accessToken();
    }

    private static String adminToken(JwtEncoder encoder, Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("roles", List.of("ADMIN"))
                .build();
        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private static void assertUnauthenticated(MvcTestResult result) {
        assertProblem(result, HttpStatus.UNAUTHORIZED, "unauthenticated",
                "Token de acesso ausente, inválido ou expirado.");
        assertThat(result.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE)).startsWith("Bearer")
                .doesNotContain("resource_metadata");
    }

    private static void assertProblem(MvcTestResult result, HttpStatus status, String type, String detail) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("urn:gestao-visitas:problem:" + type);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(detail);
        assertThat(result).bodyJson().extractingPath("$.instance").isEqualTo(USERS);
        assertThat(result).bodyJson().extractingPath("$.timestamp").isNotNull();
    }
}
