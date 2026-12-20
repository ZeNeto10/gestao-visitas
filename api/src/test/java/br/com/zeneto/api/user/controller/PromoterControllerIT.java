package br.com.zeneto.api.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PromoterControllerIT {

    private static final String PROMOTERS = "/api/v1/promoters";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    private int sequence;

    @BeforeEach
    void setUp() {
        userRepository.deleteAllInBatch();
        save("Maria Souza", Role.PROMOTER);
        save("João Lima", Role.PROMOTER);
        save("Ana Souza_Reis", Role.PROMOTER);
        save("Sônia Supervisora", Role.SUPERVISOR);
        save("Alice Administradora", Role.ADMIN);
        User inactive = save("Pedro Souza", Role.PROMOTER);
        inactive.deactivate();
        userRepository.saveAndFlush(inactive);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "SUPERVISOR"})
    void shouldListOnlyActivePromotersSortedByNameByDefault(String role) {
        assertThat(names(list(role, ""))).containsExactly("Ana Souza_Reis", "João Lima", "Maria Souza");
    }

    @Test
    void shouldListOnlyInactivePromotersWhenRequested() {
        assertThat(names(list("SUPERVISOR", "?active=false"))).containsExactly("Pedro Souza");
    }

    @Test
    void shouldReturnOnlyIdAndName() {
        assertThat(list("SUPERVISOR", "?name=lima")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"content": [{"id": "%s", "name": "João Lima"}],
                 "page": {"size": 20, "number": 0, "totalElements": 1, "totalPages": 1}}""".formatted(idOf("João Lima")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "?name=souza              | Ana Souza_Reis;Maria Souza",
        "?name=OUZ                | Ana Souza_Reis;Maria Souza",
        "?name=JOÃO               | João Lima",
        "?name=joao               | João Lima",
        "?name=Mária              | Maria Souza",
        "?name= maria             | Maria Souza",
        "?name=a_r                | Ana Souza_Reis",
        "?name=                   | Ana Souza_Reis;João Lima;Maria Souza",
        "?name=souza&active=false | Pedro Souza"
    })
    void shouldSearchAnyPartOfNameIgnoringCaseAndAccents(String query, String expected) {
        assertThat(names(list("SUPERVISOR", query))).containsExactly(expected.split(";"));
    }

    /** Os curingas do LIKE são texto comum. */
    @ParameterizedTest
    @ValueSource(strings = {"%", "m_ria", "\\", "supervisora"})
    void shouldReturnEmptyPageWhenNoPromoterMatches(String name) {
        MvcTestResult result = mvc.get().uri(PROMOTERS).param("name", name)
                .with(user("ana").roles("SUPERVISOR")).exchange();

        assertThat(result).hasStatusOk();
        assertThat(names(result)).isEmpty();
    }

    @Test
    void shouldNotRepeatOrSkipPromotersWithSameNameAcrossPages() {
        for (int i = 0; i < 10; i++) {
            save("Nome Igual", Role.PROMOTER);
        }
        List<String> ids = new ArrayList<>();
        for (int page = 0; page < 5; page++) {
            ids.addAll(read(list("SUPERVISOR", "?name=igual&size=2&page=" + page), "$.content[*].id"));
        }

        assertThat(ids).hasSize(10).doesNotHaveDuplicates().isSorted();
    }

    @ParameterizedTest
    @CsvSource({"sort, email", "name, a\u0000b"})
    void shouldReturnBadRequestWhenSortOrNameIsInvalid(String parameter, String value) {
        assertInvalid(parameter, value);
    }

    @Test
    void shouldReturnBadRequestWhenNameIsLongerThanAnyRegisteredName() {
        assertInvalid("name", "a".repeat(121));
    }

    @Test
    void shouldReturnBadRequestWhenActiveIsNotBoolean() {
        assertThat(list("SUPERVISOR", "?active=talvez")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("O valor 'talvez' é inválido para o parâmetro 'active'.");
    }

    @Test
    void shouldForbidPromoterAndRequireToken() {
        assertThat(list("PROMOTER", "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri(PROMOTERS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, Maria Souza, true", "SUPERVISOR, Maria Souza, true", "SUPERVISOR, Pedro Souza, false"})
    void shouldFindPromoterByIdEvenWhenInactive(String role, String name, boolean active) {
        UUID id = idOf(name);

        assertThat(find(role, id)).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id": "%s", "name": "%s", "active": %s}""".formatted(id, name, active));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Sônia Supervisora", "Alice Administradora"})
    void shouldReturnNotFoundWhenUserIsNotPromoter(String name) {
        assertPromoterNotFound(idOf(name));
    }

    @Test
    void shouldReturnNotFoundWhenPromoterDoesNotExist() {
        assertPromoterNotFound(UUID.randomUUID());
    }

    @Test
    void shouldForbidPromoterAndRequireTokenToFindById() {
        UUID id = idOf("Maria Souza");

        assertThat(find("PROMOTER", id)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.get().uri(PROMOTERS + "/{id}", id)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private void assertPromoterNotFound(UUID id) {
        assertThat(find("SUPERVISOR", id)).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Promotor não encontrado.");
    }

    private MvcTestResult find(String role, UUID id) {
        return mvc.get().uri(PROMOTERS + "/{id}", id).with(user("ana").roles(role)).exchange();
    }

    private UUID idOf(String name) {
        return userRepository.findAll().stream().filter(user -> user.getName().equals(name)).findFirst().orElseThrow()
                .getId();
    }

    private void assertInvalid(String parameter, String value) {
        MvcTestResult result = mvc.get().uri(PROMOTERS).param(parameter, value)
                .with(user("ana").roles("SUPERVISOR")).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(parameter);
    }

    private User save(String name, Role role) {
        return userRepository.saveAndFlush(User.create(name, "user" + sequence++ + "@example.com", "{bcrypt}hash", role,
                Instant.parse("2026-12-20T15:00:00Z")));
    }

    private MvcTestResult list(String role, String query) {
        return mvc.get().uri(PROMOTERS + query).with(user("ana").roles(role)).exchange();
    }

    private static List<String> names(MvcTestResult result) {
        return read(result, "$.content[*].name");
    }

    private static List<String> read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }
}
