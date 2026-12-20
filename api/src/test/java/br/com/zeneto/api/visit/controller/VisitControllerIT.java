package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.repository.VisitRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class VisitControllerIT {

    private static final String VISITS = "/api/v1/visits";
    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    /** Longe de hoje, para o teste não depender do horário em que roda. */
    private static final LocalDate DATE = LocalDate.now().plusDays(30);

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

    private Store store;
    private User supervisor;
    private User promoter;

    @BeforeEach
    void setUp() {
        cleanUp();
        store = saveStore("Mercado Aurora");
        supervisor = saveUser("Bruno", Role.SUPERVISOR);
        promoter = saveUser("Diego", Role.PROMOTER);
    }

    /** Também depois: visitas restantes impediriam outras classes de limpar usuários e lojas. */
    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldScheduleVisitAndFollowLocation() {
        MvcTestResult created = schedule(supervisor, """
                {"storeId": "%s", "promoterId": "%s", "scheduledDate": "%s", "notes": "Linha 1\\nLinha 2",
                 "checklist": ["Fotografar a gôndola", "Repor o estoque", "Conferir preços"]}"""
                .formatted(store.getId(), promoter.getId(), DATE));

        assertThat(created).hasStatus(HttpStatus.CREATED);
        String location = created.getResponse().getHeader(HttpHeaders.LOCATION);
        MvcTestResult found = mvc.get().uri(location).header(HttpHeaders.AUTHORIZATION, bearer(supervisor)).exchange();
        for (MvcTestResult result : List.of(created, found)) {
            assertThat(result).bodyJson().extractingPath("$.store.name").isEqualTo("Mercado Aurora");
            assertThat(result).bodyJson().extractingPath("$.promoter.id").isEqualTo(promoter.getId().toString());
            assertThat(result).bodyJson().extractingPath("$.supervisor.name").isEqualTo("Bruno");
            assertThat(result).bodyJson().extractingPath("$.scheduledDate").isEqualTo(DATE.toString());
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("SCHEDULED");
            assertThat(result).bodyJson().extractingPath("$.notes").isEqualTo("Linha 1\nLinha 2");
            assertThat(result).bodyJson().extractingPath("$.checklist[*].description").asArray()
                    .containsExactly("Fotografar a gôndola", "Repor o estoque", "Conferir preços");
            assertThat(result).bodyJson().extractingPath("$.checklist[*].done").asArray()
                    .containsExactly(false, false, false);
        }
    }

    @Test
    void shouldAllowVisitWithoutChecklist() {
        assertThat(schedule(supervisor, json(store.getId(), promoter.getId(), DATE.toString())))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson().extractingPath("$.checklist").asArray().isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"SCHEDULED", "IN_PROGRESS", "COMPLETED"})
    void shouldRejectSecondVisitOnSameDayWhenFirstIsStillValid(String status) {
        existingVisitWithStatus(status);

        assertRefusal(json(store.getId(), promoter.getId(), DATE.toString()), HttpStatus.CONFLICT, "scheduledDate",
                "Este promotor já tem uma visita a esta loja nesta data.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CANCELED", "MISSED"})
    void shouldAllowReschedulingOnSameDayWhenFirstWasCanceledOrMissed(String status) {
        existingVisitWithStatus(status);

        assertThat(schedule(supervisor, json(store.getId(), promoter.getId(), DATE.toString())))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void shouldAllowSameDayForAnotherStoreOrPromoterAndAnotherDayForSamePair() {
        existingVisitWithStatus("SCHEDULED");

        assertThat(schedule(supervisor, json(saveStore("Outra").getId(), promoter.getId(), DATE.toString())))
                .hasStatus(HttpStatus.CREATED);
        assertThat(schedule(supervisor,
                json(store.getId(), saveUser("Elisa", Role.PROMOTER).getId(), DATE.toString())))
                .hasStatus(HttpStatus.CREATED);
        assertThat(schedule(supervisor, json(store.getId(), promoter.getId(), DATE.plusDays(1).toString())))
                .hasStatus(HttpStatus.CREATED);
    }

    @Test
    void shouldEnforceUniqueVisitInDatabaseForSimultaneousRequests() {
        visitRepository.saveAndFlush(newVisit());
        Visit duplicate = newVisit();

        assertThatThrownBy(() -> visitRepository.saveAndFlush(duplicate))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, ex -> assertThat(
                        ConstraintViolations.isViolationOf(ex, "uk_visits_promoter_store_date")).isTrue());
    }

    @Test
    void shouldReturnUnprocessableWhenSchedulingRuleIsViolated() {
        assertBusinessRule(json(store.getId(), promoter.getId(), LocalDate.now().minusDays(2).toString()),
                "scheduledDate", "A visita não pode ser agendada para uma data passada.");
        assertBusinessRule(json(store.getId(), supervisor.getId(), DATE.toString()),
                "promoterId", "A visita só pode ser agendada para um usuário ativo com perfil de promotor.");
        User inactive = saveUser("Elisa", Role.PROMOTER);
        inactive.deactivate();
        userRepository.saveAndFlush(inactive);
        assertBusinessRule(json(store.getId(), inactive.getId(), DATE.toString()),
                "promoterId", "A visita só pode ser agendada para um usuário ativo com perfil de promotor.");
        store.deactivate();
        storeRepository.saveAndFlush(store);
        assertBusinessRule(json(store.getId(), promoter.getId(), DATE.toString()),
                "storeId", "A loja está inativa e não pode receber visitas.");
    }

    @Test
    void shouldReturnNotFoundWhenStoreOrPromoterDoesNotExist() {
        assertRefusal(json(UUID.randomUUID(), promoter.getId(), DATE.toString()), HttpStatus.NOT_FOUND, "storeId",
                "Loja não encontrada.");
        assertRefusal(json(store.getId(), UUID.randomUUID(), DATE.toString()), HttpStatus.NOT_FOUND, "promoterId",
                "Promotor não encontrado.");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{}                                              | promoterId,scheduledDate,storeId",
        "{\"scheduledDate\": \"2026-02-30\"}             | scheduledDate",
        "{\"storeId\": \"abc\"}                          | storeId"
    })
    void shouldReturnBadRequestListingInvalidFields(String json, String fields) {
        assertFieldErrors(schedule(supervisor, json), fields.split(","));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "\"99999-01-01\"", "\"+99999-01-01\"", "\"+999999999-12-31\"", "\"-0001-01-01\"", "\"0000-01-01\"",
        "\"2026-02-30\"", "\"2026-13-01\"", "\"21/12/2026\"", "\"2026-12-21T02:00:00Z\"", "\"amanhã\"", "\"\"", "\" \"",
        "20808", "1.5", "true", "{}", "[2026, 13, 45]", "[99999, 1, 1]"
    })
    void shouldReturnBadRequestWhenScheduledDateIsExtremeOrMalformed(String date) {
        String json = json(store.getId(), promoter.getId(), "DATE").replace("\"DATE\"", date);

        assertFieldErrors(schedule(supervisor, json), "scheduledDate");
    }

    @Test
    void shouldReturnBadRequestWhenScheduledDateIsNumberBeyondLongRange() {
        String json = json(store.getId(), promoter.getId(), "DATE").replace("\"DATE\"", "99999999999999999999");

        assertThat(schedule(supervisor, json)).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void shouldReturnUnprocessableWhenDateIsValidButBeyondOneYearOrInDistantPast() {
        for (String date : List.of("9999-12-31", LocalDate.now().plusYears(1).plusDays(2).toString())) {
            assertBusinessRule(json(store.getId(), promoter.getId(), date),
                    "scheduledDate", "A visita só pode ser agendada com até 1 ano de antecedência.");
        }
        assertBusinessRule(json(store.getId(), promoter.getId(), "0001-01-01"),
                "scheduledDate", "A visita não pode ser agendada para uma data passada.");
    }

    @Test
    void shouldReturnBadRequestPointingToInvalidChecklistItemAndNotes() {
        String base = json(store.getId(), promoter.getId(), DATE.toString()).replace("}", "");

        assertFieldErrors(schedule(supervisor, base + ", \"checklist\": [\"Ok\", \" \"]}"), "checklist[1]");
        assertFieldErrors(schedule(supervisor, base + ", \"checklist\": [null]}"), "checklist[0]");
        assertFieldErrors(schedule(supervisor, base + ", \"checklist\": [\"a\\u0000b\"]}"), "checklist[0]");
        assertFieldErrors(schedule(supervisor, base + ", \"notes\": \"a\\u0000b\"}"), "notes");
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "PROMOTER"})
    void shouldAllowOnlySupervisorToSchedule(Role role) {
        assertThat(schedule(saveUser("Outra pessoa", role), json(store.getId(), promoter.getId(), DATE.toString())))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(visitRepository.count()).isZero();
    }

    @Test
    void shouldShowVisitToItsPromoterAndAdminButHideFromOtherPromoters() {
        UUID id = visitRepository.saveAndFlush(newVisit()).getId();

        assertThat(get(promoter, id)).hasStatusOk();
        assertThat(get(saveUser("Alice", Role.ADMIN), id)).hasStatusOk();
        assertThat(get(saveUser("Elisa", Role.PROMOTER), id)).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Visita não encontrada.");
        assertThat(get(supervisor, UUID.randomUUID())).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldRequireToken() {
        assertThat(mvc.post().uri(VISITS)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri(VISITS + "/" + UUID.randomUUID())).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private void existingVisitWithStatus(String status) {
        UUID id = visitRepository.saveAndFlush(newVisit()).getId();
        transactionTemplate.executeWithoutResult(_ ->
                jdbcTemplate.update("UPDATE visits SET status = ?, status_reason = 'Teste' WHERE id = ?", status, id));
    }

    private Visit newVisit() {
        return Visit.schedule(store, promoter, supervisor, DATE, null, List.of(), DATE, NOW);
    }

    private Store saveStore(String name) {
        return storeRepository.saveAndFlush(Store.create(name, "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro",
                -23.5, -46.6, NOW));
    }

    private User saveUser(String name, Role role) {
        return userRepository.saveAndFlush(
                User.create(name, UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private String bearer(User user) {
        return "Bearer " + tokenService.issue(user).accessToken();
    }

    private MvcTestResult schedule(User actor, String json) {
        return mvc.post().uri(VISITS).header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult get(User actor, UUID id) {
        return mvc.get().uri(VISITS + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer(actor)).exchange();
    }

    private void assertBusinessRule(String json, String field, String detail) {
        assertRefusal(json, HttpStatus.UNPROCESSABLE_CONTENT, field, detail);
    }

    private void assertRefusal(String json, HttpStatus status, String field, String detail) {
        assertThat(schedule(supervisor, json)).hasStatus(status).bodyJson().isLenientlyEqualTo("""
                {"detail": "%1$s", "errors": [{"field": "%2$s", "message": "%1$s"}]}""".formatted(detail, field));
    }

    private static void assertFieldErrors(MvcTestResult result, String... fields) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly((Object[]) fields);
    }

    private static String json(UUID storeId, UUID promoterId, String date) {
        return "{\"storeId\": \"%s\", \"promoterId\": \"%s\", \"scheduledDate\": \"%s\"}"
                .formatted(storeId, promoterId, date);
    }
}
