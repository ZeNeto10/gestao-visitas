package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.repository.VisitRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class VisitQueryIT {

    private static final String VISITS = "/api/v1/visits";
    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final LocalDate DEC_19 = LocalDate.of(2026, 12, 19);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private VisitRepository visitRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Store aurora;
    private Store boreal;
    private User supervisor;
    private User diego;
    private User elisa;

    /** As observações identificam cada visita nas asserções. */
    @BeforeEach
    void setUp() {
        cleanUp();
        aurora = saveStore("Aurora");
        boreal = saveStore("Boreal");
        supervisor = saveUser("Bruno", Role.SUPERVISOR);
        diego = saveUser("Diego", Role.PROMOTER);
        elisa = saveUser("Elisa", Role.PROMOTER);
        saveVisit("A", aurora, diego, DEC_19);
        saveVisit("B", boreal, diego, DEC_19.plusDays(1));
        saveVisit("C", aurora, elisa, DEC_19.plusDays(2));
        UUID canceled = saveVisit("D", boreal, elisa, DEC_19.plusDays(3)).getId();
        transactionTemplate.executeWithoutResult(_ ->
                jdbcTemplate.update("UPDATE visits SET status = 'CANCELED', status_reason = 'Teste' WHERE id = ?", canceled));
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldListAllVisitsFromLatestDateToSupervisorAndAdmin() {
        assertThat(notes(list(supervisor, ""))).containsExactly("D", "C", "B", "A");
        assertThat(notes(list(saveUser("Alice", Role.ADMIN), ""))).containsExactly("D", "C", "B", "A");
    }

    @Test
    void shouldReturnSummaryWithoutChecklist() {
        MvcTestResult result = list(supervisor, "?storeId=" + aurora.getId() + "&promoterId=" + diego.getId());

        assertThat(result).bodyJson().extractingPath("$.content[0]").asMap().containsOnlyKeys(
                "id", "store", "promoter", "supervisor", "scheduledDate", "status", "allowedActions", "notes",
                "completedWithPendingItems", "pendingItemsCount", "closedBySupervisor", "createdAt");
        assertThat(result).bodyJson().extractingPath("$.content[0].store").asMap()
                .containsOnlyKeys("id", "name", "address", "city", "state").containsEntry("name", "Aurora");
        assertThat(result).bodyJson().extractingPath("$.content[0].promoter.name").isEqualTo("Diego");
        assertThat(result).bodyJson().extractingPath("$.content[0].supervisor.name").isEqualTo("Bruno");
        assertThat(result).bodyJson().extractingPath("$.content[0].scheduledDate").isEqualTo("2026-12-19");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "?from=2026-12-20&to=2026-12-21,        C B",
        "?from=2026-12-20&to=2026-12-20,        B",
        "?from=2026-12-21,                      D C",
        "?to=2026-12-20,                        B A",
        "?from=&to=&status=&storeId=,           D C B A",
        "?status=CANCELED,                      D",
        "?status=SCHEDULED&from=2026-12-20,     C B",
        "?from=0001-01-01&to=9999-12-31,        D C B A",
        "?from=2027-01-01,                      -",
        "?status=COMPLETED,                     -"
    })
    void shouldCombineFiltersWithInclusivePeriod(String query, String expected) {
        assertThat(notes(list(supervisor, query)))
                .containsExactlyElementsOf(expected == null ? List.of() : List.of(expected.split(" ")));
    }

    @Test
    void shouldFilterByStoreAndPromoter() {
        assertThat(notes(list(supervisor, "?storeId=" + aurora.getId()))).containsExactly("C", "A");
        assertThat(notes(list(supervisor, "?promoterId=" + elisa.getId()))).containsExactly("D", "C");
        assertThat(notes(list(supervisor, "?storeId=" + aurora.getId() + "&promoterId=" + elisa.getId())))
                .containsExactly("C");
        assertThat(notes(list(supervisor, "?promoterId=" + UUID.randomUUID()))).isEmpty();
    }

    @Test
    void shouldShowOnlyOwnVisitsToPromoterIgnoringPromoterFilter() {
        assertThat(notes(list(diego, ""))).containsExactly("B", "A");
        assertThat(notes(list(diego, "?promoterId=" + elisa.getId()))).containsExactly("B", "A");
        assertThat(notes(list(diego, "?promoterId=" + elisa.getId() + "&storeId=" + aurora.getId())))
                .containsExactly("A");
    }

    @Test
    void shouldSortAndPaginateWithoutRepeatingVisitsOnTheSameDate() {
        assertThat(notes(list(supervisor, "?sort=scheduledDate,asc&size=2"))).containsExactly("A", "B");
        for (int i = 0; i < 6; i++) {
            saveVisit("X" + i, saveStore("Loja " + i), diego, DEC_19.plusDays(10));
        }
        List<String> notes = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            MvcTestResult result = list(supervisor, "?from=2026-12-29&size=2&page=" + page);
            assertThat(result).bodyJson().extractingPath("$.page.totalElements").isEqualTo(6);
            notes.addAll(notes(result));
        }

        assertThat(notes).containsExactly("X0", "X1", "X2", "X3", "X4", "X5");
    }

    /** Cada visita tem loja e promotor próprios: com N+1, o total de consultas cresceria com a página. */
    @Test
    void shouldListStoreAddressesWithTheSameQueriesWhateverThePageSize() {
        for (int i = 0; i < 20; i++) {
            saveVisit("Y" + i, saveStore("Loja " + i, "Rua Nova, " + i), saveUser("Promotor " + i, Role.PROMOTER),
                    DEC_19.plusDays(10));
        }

        for (int size : List.of(1, 20)) {
            statistics().clear();
            MvcTestResult result = list(supervisor, "?from=2026-12-20&size=" + size);

            assertThat(read(result, "$.content[*].store.address")).hasSize(size).doesNotHaveDuplicates()
                    .allMatch(address -> address.startsWith("Rua Nova, "));
            assertThat(statistics().getPrepareStatementCount()).as("página e total").isEqualTo(2);
        }
    }

    @Test
    void shouldLoadVisitDetailsWithStoreAddressInSingleQuery() {
        Visit visit = saveVisit("Z", aurora, diego, DEC_19.plusDays(10));
        statistics().clear();

        MvcTestResult result = list(supervisor, "/" + visit.getId());

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.store").asMap().containsExactlyInAnyOrderEntriesOf(Map.of(
                "id", aurora.getId().toString(), "name", "Aurora", "address", "Rua A, 1", "city", "São Paulo",
                "state", "SP"));
        assertThat(statistics().getPrepareStatementCount()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"99999-01-01", "%2B99999-01-01", "%2B999999999-12-31", "-0001-01-01", "0000-01-01",
        "2026-02-30", "2026-13-01", "21/12/2026", "20/12/26", "2026-12-21T00:00:00Z", "2026-12-21%2B05:00", "20808",
        "ontem", "a%00b"})
    void shouldReturnBadRequestWhenPeriodHasExtremeOrMalformedDate(String date) {
        for (String field : List.of("from", "to")) {
            MvcTestResult result = list(supervisor, "?" + field + "=" + date);

            assertFieldError(result, field);
            assertThat(result).bodyText().doesNotContain("java.", "Failed to convert");
        }
    }

    @Test
    void shouldReturnBadRequestWhenPeriodIsReversed() {
        MvcTestResult result = list(supervisor, "?from=2026-12-21&to=2026-12-20");

        assertFieldError(result, "from");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("a data inicial não pode ser posterior à data final (to)");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "?status=ABERTA  | status     | valor inválido; valores aceitos: SCHEDULED, IN_PROGRESS, COMPLETED, MISSED, CANCELED",
        "?storeId=abc    | storeId    | valor com formato inválido",
        "?promoterId=abc | promoterId | valor com formato inválido",
        "?sort=version   | sort       | ordenação permitida somente por: [scheduledDate, status, createdAt]"
    })
    void shouldReturnBadRequestInPortugueseWhenOtherParametersAreInvalid(String query, String field, String message) {
        MvcTestResult result = list(supervisor, query);

        assertFieldError(result, field);
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo(message);
    }

    @Test
    void shouldRequireToken() {
        assertThat(mvc.get().uri(VISITS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private Visit saveVisit(String notes, Store store, User promoter, LocalDate date) {
        return visitRepository.saveAndFlush(Visit.schedule(store, promoter, supervisor, date, notes,
                List.of("Fotografar", "Repor"), DEC_19, NOW));
    }

    /** Ligadas no perfil de teste. */
    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    private Store saveStore(String name) {
        return saveStore(name, "Rua A, 1");
    }

    private Store saveStore(String name, String address) {
        return storeRepository.saveAndFlush(Store.create(name, address, "São Paulo", BrazilianState.SP, "Centro",
                -23.5, -46.6, NOW));
    }

    private User saveUser(String name, Role role) {
        return userRepository.saveAndFlush(
                User.create(name, UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    /** {@code URI.create}: a query já vem codificada. */
    private MvcTestResult list(User actor, String query) {
        return mvc.get().uri(URI.create(VISITS + query))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(actor).accessToken()).exchange();
    }

    private static List<String> notes(MvcTestResult result) {
        return read(result, "$.content[*].notes");
    }

    private static List<String> read(MvcTestResult result, String path) {
        assertThat(result).hasStatusOk();
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8), path);
    }

    private static void assertFieldError(MvcTestResult result, String field) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }
}
