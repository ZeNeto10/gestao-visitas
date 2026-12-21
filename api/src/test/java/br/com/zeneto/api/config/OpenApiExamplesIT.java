package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/** Os exemplos do Swagger precisam ser completos, coerentes e iguais ao que a API responde. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OpenApiExamplesIT {

    private static final JsonMapper JSON = new JsonMapper();

    /** Recusas causadas por um campo da requisição, que também trazem {@code errors}. */
    private static final Set<String> SCHEDULING_REFUSALS =
            Set.of("post /api/v1/visits 404", "post /api/v1/visits 409", "post /api/v1/visits 422");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    private JsonNode docs;
    private User admin;

    @BeforeEach
    void readDocs() throws UnsupportedEncodingException {
        docs = body(mvc.get().uri("/v3/api-docs").with(user("ana@example.com")).exchange());
    }

    @BeforeEach
    void saveAdmin() {
        admin = userRepository.saveAndFlush(
                User.create("Alice", "alice.docs@example.com", "{bcrypt}hash", Role.ADMIN, Instant.now()));
    }

    @AfterEach
    void deleteAdmin() {
        userRepository.delete(admin);
    }

    @Test
    void shouldDocumentEveryErrorWithCompleteExample() {
        List<String> checked = new ArrayList<>();
        SoftAssertions softly = new SoftAssertions();
        docs.path("paths").forEachEntry((path, operations) -> operations.forEachEntry((method, operation) ->
                operation.path("responses").forEachEntry((status, response) -> {
                    if (status.startsWith("2")) {
                        return;
                    }
                    String name = method + " " + path + " " + status;
                    JsonNode example = response.path("content").path("application/problem+json").path("example");
                    softly.assertThat(example.propertyNames()).as(name)
                            .contains("type", "title", "status", "detail", "instance", "timestamp");
                    softly.assertThat(example.path("status").asInt()).as(name).isEqualTo(Integer.parseInt(status));
                    softly.assertThat(example.path("detail").asString("")).as(name).isNotBlank();
                    softly.assertThat(example.path("instance").asString("")).as(name)
                            .matches(path.replaceAll("\\{\\w+}", "[0-9a-f-]{36}"));
                    softly.assertThat(example.path("errors").isEmpty()).as(name).isEqualTo(
                            !"400".equals(status) && !SCHEDULING_REFUSALS.contains(name));
                    checked.add(name);
                })));
        softly.assertAll();
        assertThat(checked).hasSizeGreaterThan(60);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', nullValues = "-", textBlock = """
            POST  | /api/v1/auth/login                       | 400 | -          | -       | {"email":"ana","password":"x"}
            POST  | /api/v1/auth/login                       | 401 | -          | -       | {"email":"ana@example.com","password":"x"}
            GET   | /api/v1/auth/me                          | 401 | -          | -       | -
            GET   | /api/v1/auth/me                          | 403 | PROMOTER   | -       | -
            PATCH | /api/v1/auth/password                    | 400 | PROMOTER   | -       | {"currentPassword":"S3nh@Forte","newPassword":"curta"}
            PATCH | /api/v1/auth/password                    | 401 | -          | -       | {"currentPassword":"S3nh@Forte","newPassword":"N0va@Senha"}
            PATCH | /api/v1/auth/password                    | 403 | PROMOTER   | -       | {"currentPassword":"S3nh@Forte","newPassword":"N0va@Senha"}
            PATCH | /api/v1/auth/password                    | 422 | ADMIN      | -       | {"currentPassword":"errada","newPassword":"N0va@Senha"}
            GET   | /api/v1/users                            | 400 | ADMIN      | ?sort=x | -
            GET   | /api/v1/users                            | 401 | -          | -       | -
            GET   | /api/v1/users                            | 403 | PROMOTER   | -       | -
            POST  | /api/v1/users                            | 400 | ADMIN      | -       | {"name":"Ana","email":"ana","password":"S3nh@Forte","role":"ADMIN"}
            GET   | /api/v1/users/{id}                       | 404 | ADMIN      | -       | -
            POST  | /api/v1/users                            | 403 | EX_ADMIN   | -       | {"name":"Ana","email":"ana@example.com","password":"S3nh@Forte","role":"ADMIN"}
            PATCH | /api/v1/users/{id}                       | 400 | ADMIN      | -       | {"role":"X"}
            PATCH | /api/v1/users/{id}                       | 403 | EX_ADMIN   | -       | {}
            PATCH | /api/v1/users/{id}                       | 404 | ADMIN      | -       | {}
            PATCH | /api/v1/users/{id}/deactivate            | 403 | EX_ADMIN   | -       | -
            PATCH | /api/v1/users/{id}/deactivate            | 404 | ADMIN      | -       | -
            PATCH | /api/v1/users/{id}/activate              | 403 | EX_ADMIN   | -       | -
            PATCH | /api/v1/users/{id}/activate              | 404 | ADMIN      | -       | -
            PATCH | /api/v1/users/{id}/password              | 400 | ADMIN      | -       | {"newPassword":"curta"}
            PATCH | /api/v1/users/{id}/password              | 403 | EX_ADMIN   | -       | {"newPassword":"N0va@Senha"}
            PATCH | /api/v1/users/{id}/password              | 404 | ADMIN      | -       | {"newPassword":"N0va@Senha"}
            GET   | /api/v1/promoters                        | 400 | SUPERVISOR | ?sort=x | -
            GET   | /api/v1/promoters                        | 401 | -          | -       | -
            GET   | /api/v1/promoters                        | 403 | PROMOTER   | -       | -
            GET   | /api/v1/promoters/{id}                   | 403 | PROMOTER   | -       | -
            GET   | /api/v1/promoters/{id}                   | 404 | SUPERVISOR | -       | -
            GET   | /api/v1/stores                           | 400 | SUPERVISOR | ?sort=x | -
            GET   | /api/v1/stores/{id}                      | 404 | SUPERVISOR | -       | -
            PATCH | /api/v1/stores/{id}                      | 400 | SUPERVISOR | -       | {"latitude":1}
            PATCH | /api/v1/stores/{id}                      | 403 | PROMOTER   | -       | {}
            PATCH | /api/v1/stores/{id}                      | 404 | SUPERVISOR | -       | {}
            PATCH | /api/v1/stores/{id}/deactivate           | 404 | SUPERVISOR | -       | -
            PATCH | /api/v1/stores/{id}/activate             | 404 | SUPERVISOR | -       | -
            POST  | /api/v1/visits                           | 404 | SUPERVISOR | -       | {"storeId":"019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d99","promoterId":"019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d99","scheduledDate":"2026-12-21"}
            GET   | /api/v1/visits                           | 400 | SUPERVISOR | ?from=2026-12-21&to=2026-12-20 | -
            GET   | /api/v1/visits/me/today                  | 400 | PROMOTER   | ?sort=x | -
            GET   | /api/v1/visits/me/week                   | 400 | PROMOTER   | ?sort=x | -
            GET   | /api/v1/visits/me/week                   | 403 | SUPERVISOR | -       | -
            GET   | /api/v1/visits/{id}                      | 404 | SUPERVISOR | -       | -
            PATCH | /api/v1/visits/{id}/check-in             | 400 | PROMOTER   | -       | {"latitude":1}
            PATCH | /api/v1/visits/{id}/check-in             | 403 | PROMOTER   | -       | {"latitude":1,"longitude":1}
            PATCH | /api/v1/visits/{id}/checklist/{itemId}   | 400 | PROMOTER   | -       | {}
            PATCH | /api/v1/visits/{id}/checklist/{itemId}   | 403 | PROMOTER   | -       | {"done":true}
            PATCH | /api/v1/visits/{id}/check-out            | 400 | PROMOTER   | -       | {"latitude":1}
            PATCH | /api/v1/visits/{id}/check-out            | 403 | PROMOTER   | -       | -
            PATCH | /api/v1/visits/{id}/cancel               | 400 | SUPERVISOR | -       | {"reason":" "}
            PATCH | /api/v1/visits/{id}/cancel               | 404 | SUPERVISOR | -       | {"reason":"x"}
            PATCH | /api/v1/visits/{id}/miss                 | 400 | SUPERVISOR | -       | {"reason":" "}
            PATCH | /api/v1/visits/{id}/miss                 | 404 | SUPERVISOR | -       | -
            PATCH | /api/v1/visits/{id}/close                | 400 | SUPERVISOR | -       | {"reason":" "}
            PATCH | /api/v1/visits/{id}/close                | 404 | SUPERVISOR | -       | -
            """)
    void shouldDocumentSameErrorTheApiReturns(String method, String path, String status, String role, String query,
            String requestBody) throws UnsupportedEncodingException {
        ObjectNode documented = (ObjectNode) docs.path("paths").path(path).path(method.toLowerCase())
                .path("responses").path(status).path("content").path("application/problem+json").path("example");

        var request = mvc.method(HttpMethod.valueOf(method))
                .uri(documented.path("instance").asString() + (query == null ? "" : query));
        if (requestBody != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(requestBody);
        }
        if (role != null) {
            // EX_ADMIN tem o perfil no token, mas não é um ADMIN ativo no banco
            String subject = "ADMIN".equals(role) ? admin.getId().toString() : "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d99";
            request.with(jwt().jwt(token -> token.subject(subject))
                    .authorities(new SimpleGrantedAuthority("ROLE_" + role.replace("EX_", ""))));
        }
        ObjectNode returned = (ObjectNode) body(request.exchange());

        documented.remove("timestamp");
        returned.remove("timestamp");
        assertThat(returned).isEqualTo(documented);
    }

    @ParameterizedTest
    @CsvSource({
        "post,  /api/v1/visits,                          201, SCHEDULED",
        "patch, /api/v1/visits/{id}/check-in,            200, IN_PROGRESS",
        "patch, /api/v1/visits/{id}/checklist/{itemId},  200, IN_PROGRESS",
        "patch, /api/v1/visits/{id}/check-out,           200, COMPLETED",
        "patch, /api/v1/visits/{id}/cancel,              200, CANCELED",
        "patch, /api/v1/visits/{id}/miss,                200, MISSED",
        "patch, /api/v1/visits/{id}/close,               200, COMPLETED"
    })
    void shouldShowVisitInTheSituationLeftByEachAction(String method, String path, String status, String situation) {
        JsonNode visit = success(method, path, status).path("example");

        assertThat(visit.path("status").asString()).isEqualTo(situation);
        assertCoherent(visit);
        assertThat(visit.path("closedBySupervisor").asBoolean()).isEqualTo(path.endsWith("/close"));
    }

    @Test
    void shouldShowOneCoherentExampleForEachVisitSituation() {
        List<String> situations = new ArrayList<>();
        success("get", "/api/v1/visits/{id}", "200").path("examples").forEachEntry((_, example) -> {
            assertCoherent(example.path("value"));
            situations.add(example.path("value").path("status").asString());
        });

        assertThat(situations).containsExactly(
                "SCHEDULED", "IN_PROGRESS", "COMPLETED", "COMPLETED", "CANCELED", "MISSED");
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/visits, 2", "/api/v1/visits/me/today, 1", "/api/v1/visits/me/week, 2"})
    void shouldShowCoherentVisitsInListings(String path, int visits) {
        JsonNode example = success("get", path, "200").path("example");

        assertThat(example.path("content")).hasSize(visits);
        assertThat(example.path("page").path("totalElements").asInt()).isEqualTo(visits);
        example.path("content").forEach(visit -> {
            assertThat(visit.path("completedWithPendingItems").isBoolean())
                    .isEqualTo("COMPLETED".equals(visit.path("status").asString()));
            assertThat(visit.path("allowedActions").isArray()).isTrue();
        });
    }

    @Test
    void shouldDocumentSuccessResponsesAsJson() {
        JsonNode content = docs.path("paths").path("/api/v1/stores").path("get").path("responses").path("200")
                .path("content");

        assertThat(content.propertyNames()).containsExactly("application/json");
    }

    private JsonNode success(String method, String path, String status) {
        return docs.path("paths").path(path).path(method).path("responses").path(status).path("content")
                .path("application/json");
    }

    /** Campos que só existem em certas situações: presentes nelas e nulos nas demais. */
    private static void assertCoherent(JsonNode visit) {
        String status = visit.path("status").asString();
        boolean closed = visit.path("closedBySupervisor").asBoolean();
        boolean completed = "COMPLETED".equals(status);

        assertThat(visit.path("promoter").path("name").asString())
                .isNotEqualTo(visit.path("supervisor").path("name").asString());
        assertThat(visit.path("checkIn").isObject()).isEqualTo(completed || "IN_PROGRESS".equals(status));
        assertThat(visit.path("checkOut").isObject()).isEqualTo(completed && !closed);
        assertThat(visit.path("closure").isObject()).isEqualTo(closed);
        assertThat(visit.path("dismissal").isObject()).isEqualTo("CANCELED".equals(status) || "MISSED".equals(status));
        assertThat(visit.path("statusReason").isString())
                .isEqualTo(closed || "CANCELED".equals(status) || "MISSED".equals(status));
        assertThat(visit.path("completedWithPendingItems").isBoolean()).isEqualTo(completed);
        // Nenhuma ação depois do fim da visita; antes dele, o supervisor ou o promotor tem alguma
        assertThat(visit.path("allowedActions").isArray()).isTrue();
        assertThat(visit.path("allowedActions").isEmpty())
                .isEqualTo(completed || "CANCELED".equals(status) || "MISSED".equals(status));
        // Campos sem valor aparecem como nulos, assim como na API
        assertThat(visit.propertyNames()).contains("checkIn", "checkOut", "closure", "dismissal", "statusReason",
                "completedWithPendingItems", "pendingItemsCount");
    }

    private static JsonNode body(MvcTestResult result) throws UnsupportedEncodingException {
        return JSON.readTree(result.getResponse().getContentAsString());
    }
}
