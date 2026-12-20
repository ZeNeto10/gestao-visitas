package br.com.zeneto.api.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class LoginRateLimitIT {

    private static final String EMAIL = "maria@example.com";
    private static final String UNKNOWN_EMAIL = "ninguem@example.com";
    private static final String PASSWORD = "S3nh@Forte";
    private static final String WRONG_PASSWORD = "senha-errada-123";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final String ip = LoginClients.uniqueIp();

    @BeforeEach
    void setUp() {
        userRepository.deleteAllInBatch();
        userRepository.saveAndFlush(User.create("Maria", EMAIL, passwordEncoder.encode(PASSWORD), Role.SUPERVISOR,
                Instant.parse("2026-12-19T15:00:00Z")));
    }

    @Test
    void shouldReturnTooManyRequestsWithRetryAfterEvenForCorrectPassword(CapturedOutput output) {
        assertThat(statuses(EMAIL, 5)).containsOnly(401);

        MvcTestResult blocked = login(EMAIL, PASSWORD, ip);

        assertThat(blocked).hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(blocked).bodyJson().extractingPath("$.type")
                .isEqualTo("urn:gestao-visitas:problem:too-many-requests");
        assertThat(blocked).bodyJson().extractingPath("$.detail")
                .isEqualTo("Muitas tentativas de login. Aguarde e tente novamente.");
        assertThat(retryAfter(blocked)).isBetween(840, 900);
        assertThat(login(EMAIL, PASSWORD, LoginClients.uniqueIp())).hasStatusOk();
        assertThat(output).contains("Falha de autenticação").doesNotContain(EMAIL).doesNotContain(WRONG_PASSWORD);
    }

    @Test
    void shouldLimitExistingAndUnknownEmailsIdentically() throws Exception {
        String otherIp = LoginClients.uniqueIp();

        for (int attempt = 1; attempt <= 8; attempt++) {
            MvcTestResult existing = login(EMAIL, WRONG_PASSWORD, ip);
            MvcTestResult unknown = login(UNKNOWN_EMAIL, WRONG_PASSWORD, otherIp);

            assertThat(existing).hasStatus(attempt <= 5 ? HttpStatus.UNAUTHORIZED : HttpStatus.TOO_MANY_REQUESTS);
            assertThat(unknown).hasStatus(existing.getResponse().getStatus());
            assertThat(bodyWithoutTimestamp(unknown)).isEqualTo(bodyWithoutTimestamp(existing));
            assertThat(unknown.getResponse().getHeaderNames())
                    .containsExactlyInAnyOrderElementsOf(existing.getResponse().getHeaderNames());
            if (attempt > 5) {
                assertThat(retryAfter(unknown)).isCloseTo(retryAfter(existing), within(5));
            }
        }
    }

    @Test
    void shouldIgnoreEmailCaseAndForgedForwardedHeader() {
        assertThat(statuses(EMAIL, 5)).containsOnly(401);

        assertThat(mvc.post().uri("/api/v1/auth/login")
                .with(LoginClients.from(ip))
                .header("X-Forwarded-For", "198.51.100.9")
                .header("Forwarded", "for=198.51.100.9")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(EMAIL.toUpperCase(Locale.ROOT), WRONG_PASSWORD)))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void shouldRejectOnlyExcessWhenAttemptsAreSimultaneous() throws Exception {
        List<Integer> sameEmail = simultaneously(Collections.nCopies(20, EMAIL), ip);
        assertThat(sameEmail).containsOnly(401, 429);
        assertThat(Collections.frequency(sameEmail, 401)).isEqualTo(5);

        List<String> emails = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            emails.add("pessoa" + i + "@example.com");
        }
        List<Integer> sameIp = simultaneously(emails, LoginClients.uniqueIp());
        assertThat(sameIp).containsOnly(401, 429);
        assertThat(Collections.frequency(sameIp, 401)).isEqualTo(30);
    }

    private List<Integer> simultaneously(List<String> emails, String clientIp) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService executor = Executors.newFixedThreadPool(emails.size())) {
            for (String email : emails) {
                results.add(executor.submit(() -> {
                    start.await();
                    return login(email, WRONG_PASSWORD, clientIp).getResponse().getStatus();
                }));
            }
            start.countDown();
        }
        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> result : results) {
            statuses.add(result.get());
        }
        return statuses;
    }

    private List<Integer> statuses(String email, int attempts) {
        List<Integer> statuses = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            statuses.add(login(email, WRONG_PASSWORD, ip).getResponse().getStatus());
        }
        return statuses;
    }

    private MvcTestResult login(String email, String password, String clientIp) {
        return mvc.post().uri("/api/v1/auth/login")
                .with(LoginClients.from(clientIp))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(email, password))
                .exchange();
    }

    private static String body(String email, String password) {
        return "{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password);
    }

    private static int retryAfter(MvcTestResult result) {
        return Integer.parseInt(result.getResponse().getHeader(HttpHeaders.RETRY_AFTER));
    }

    private static String bodyWithoutTimestamp(MvcTestResult result) throws UnsupportedEncodingException {
        return result.getResponse().getContentAsString().replaceAll("\"timestamp\":\"[^\"]+\"", "");
    }
}
