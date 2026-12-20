package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;
import org.assertj.core.api.SoftAssertions;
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

/** Os exemplos de erro do Swagger precisam ser completos e iguais ao que a API responde. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OpenApiExamplesIT {

    private static final JsonMapper JSON = new JsonMapper();

    @Autowired
    private MockMvcTester mvc;

    private JsonNode docs;

    @BeforeEach
    void readDocs() throws UnsupportedEncodingException {
        docs = body(mvc.get().uri("/v3/api-docs").with(user("ana@example.com")).exchange());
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
                    softly.assertThat(example.path("errors").isEmpty()).as(name).isEqualTo(!"400".equals(status));
                    checked.add(name);
                })));
        softly.assertAll();
        assertThat(checked).hasSizeGreaterThan(60);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', nullValues = "-", textBlock = """
            POST  | /api/v1/auth/login                       | 400 | -          | -       | {"email":"ana","password":"x"}
            POST  | /api/v1/auth/login                       | 401 | -          | -       | {"email":"ana@example.com","password":"x"}
            GET   | /api/v1/users                            | 400 | ADMIN      | ?sort=x | -
            GET   | /api/v1/users                            | 401 | -          | -       | -
            GET   | /api/v1/users                            | 403 | PROMOTER   | -       | -
            POST  | /api/v1/users                            | 400 | ADMIN      | -       | {"name":"Ana","email":"ana","password":"S3nh@Forte","role":"ADMIN"}
            GET   | /api/v1/users/{id}                       | 404 | ADMIN      | -       | -
            PATCH | /api/v1/users/{id}                       | 400 | ADMIN      | -       | {"role":"X"}
            PATCH | /api/v1/users/{id}                       | 404 | ADMIN      | -       | {}
            PATCH | /api/v1/users/{id}/deactivate            | 404 | ADMIN      | -       | -
            PATCH | /api/v1/users/{id}/activate              | 404 | ADMIN      | -       | -
            GET   | /api/v1/stores                           | 400 | SUPERVISOR | ?sort=x | -
            GET   | /api/v1/stores/{id}                      | 404 | SUPERVISOR | -       | -
            PATCH | /api/v1/stores/{id}                      | 400 | SUPERVISOR | -       | {"latitude":1}
            PATCH | /api/v1/stores/{id}                      | 403 | PROMOTER   | -       | {}
            PATCH | /api/v1/stores/{id}                      | 404 | SUPERVISOR | -       | {}
            PATCH | /api/v1/stores/{id}/deactivate           | 404 | SUPERVISOR | -       | -
            PATCH | /api/v1/stores/{id}/activate             | 404 | SUPERVISOR | -       | -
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
            request.with(jwt().jwt(token -> token.subject("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d99"))
                    .authorities(new SimpleGrantedAuthority("ROLE_" + role)));
        }
        ObjectNode returned = (ObjectNode) body(request.exchange());

        documented.remove("timestamp");
        returned.remove("timestamp");
        assertThat(returned).isEqualTo(documented);
    }

    @Test
    void shouldShowDistinctStoreAndPeopleInVisitExamples() {
        for (String schema : List.of("VisitResponse", "VisitSummaryResponse")) {
            JsonNode properties = docs.path("components").path("schemas").path(schema).path("properties");
            assertThat(properties.path("store").path("example").path("name").asString()).isEqualTo("Mercado Aurora");
            assertThat(properties.path("promoter").path("example").path("name").asString()).isEqualTo("Diego Dias");
            assertThat(properties.path("supervisor").path("example").path("name").asString())
                    .isEqualTo("Bruno Barbosa");
        }
    }

    @Test
    void shouldDocumentSuccessResponsesAsJson() {
        JsonNode content = docs.path("paths").path("/api/v1/visits").path("get").path("responses").path("200")
                .path("content");

        assertThat(content.propertyNames()).containsExactly("application/json");
    }

    private static JsonNode body(MvcTestResult result) throws UnsupportedEncodingException {
        return JSON.readTree(result.getResponse().getContentAsString());
    }
}
