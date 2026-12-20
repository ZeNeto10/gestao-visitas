package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * O {@code openapi.json} versionado é o contrato usado para gerar o cliente do painel web.
 *
 * <p>Para atualizá-lo depois de uma mudança na API:
 * {@code ./mvnw verify -Dit.test=OpenApiContractIT -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false
 * -Djacoco.skip -Dopenapi.update=true}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OpenApiContractIT {

    private static final Path CONTRACT = Path.of("openapi.json");
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT, SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    @Autowired
    private MockMvcTester mvc;

    private Map<String, Object> contract;
    private JsonNode docs;

    @BeforeEach
    void readDocs() {
        String body = new String(mvc.get().uri("/v3/api-docs").with(user("ana@example.com")).exchange()
                .getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        contract = JSON.readValue(body, new TypeReference<>() { });
        docs = JSON.valueToTree(contract);
    }

    @Test
    void shouldMatchVersionedContract() throws IOException {
        String current = canonical(contract);
        if (Boolean.getBoolean("openapi.update")) {
            Files.writeString(CONTRACT, current);
        }

        assertThat(CONTRACT).content()
                .as("api/openapi.json está desatualizado; o comando para atualizá-lo está no README da API")
                .isEqualTo(current);
    }

    @ParameterizedTest
    @ValueSource(strings = {"VisitResponse", "VisitSummaryResponse", "VisitReference", "VisitStore", "ChecklistItem",
            "VisitCheckOut", "VisitDismissal", "StoreResponse", "CheckInSettingsResponse", "UserResponse",
            "PromoterResponse", "PromoterDetailsResponse", "UpdatedUserResponse", "LoginResponse",
            "CurrentUserResponse", "DeactivationResponse", "PagedModelVisitSummaryResponse", "PageMetadata"})
    void shouldRequireEveryFieldOfResponses(String schema) {
        assertThat(strings(schema(schema).path("required")))
                .containsExactlyInAnyOrderElementsOf(schema(schema).path("properties").propertyNames())
                .isNotEmpty();
    }

    @ParameterizedTest
    @CsvSource({"checkIn, VisitCheckIn", "checkOut, VisitCheckOut", "closure, VisitClosure",
        "dismissal, VisitDismissal"})
    void shouldDescribeNullableObjectsAsObjectOrNull(String field, String type) {
        JsonNode options = schema("VisitResponse").path("properties").path(field).path("oneOf");

        assertThat(options.path(0).path("$ref").asString()).isEqualTo("#/components/schemas/" + type);
        assertThat(options.path(1).path("type").asString()).isEqualTo("null");
    }

    @Test
    void shouldKeepOptionalFieldsOfRequestsOptional() {
        assertThat(strings(schema("ScheduleVisitRequest").path("required")))
                .containsExactlyInAnyOrder("storeId", "promoterId", "scheduledDate");
        assertThat(schema("UpdateStoreRequest").has("required")).isFalse();
    }

    @Test
    void shouldDescribeProblemDetailAsReturned() {
        assertThat(schema("ProblemDetail").path("properties").propertyNames()).containsExactlyInAnyOrder(
                "type", "title", "status", "detail", "instance", "timestamp", "errors");
        assertThat(strings(schema("ProblemDetail").path("required"))).doesNotContain("errors").hasSize(6);
        assertThat(strings(schema("FieldViolation").path("required"))).containsExactly("field", "message");
    }

    @Test
    void shouldNameEveryOperationUniquely() {
        List<String> ids = new ArrayList<>();
        docs.path("paths").forEach(path -> path.forEach(operation -> ids.add(operation.path("operationId").asString())));

        assertThat(ids).doesNotHaveDuplicates().contains("visitFindById", "storeFindById", "authLogin")
                .allMatch(id -> id.matches("[a-zA-Z]+"));
    }

    private JsonNode schema(String name) {
        return docs.path("components").path("schemas").path(name);
    }

    private static List<String> strings(JsonNode array) {
        return array.valueStream().map(JsonNode::asString).toList();
    }

    /** Chaves e tags em ordem fixa, e sem o endereço do servidor: só mudanças reais alteram o arquivo. */
    private static String canonical(Map<String, Object> contract) {
        contract.remove("servers");
        contract.computeIfPresent("tags", (_, tags) -> JSON.convertValue(tags,
                        new TypeReference<List<Map<String, Object>>>() { }).stream()
                .sorted(Comparator.comparing(tag -> tag.get("name").toString())).toList());
        return JSON.writeValueAsString(contract).replace("\r\n", "\n") + "\n";
    }
}
