package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import br.com.zeneto.api.DatabaseLocks;
import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.repository.VisitRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** Cancelamento e registro de visita não realizada. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class VisitClosingIT {

    private static final String VISITS = "/api/v1/visits/";
    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final String REASON = "{\"reason\": \"Loja em reforma\"}";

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
    private OperationCalendar calendar;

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
        store = storeRepository.saveAndFlush(Store.create("Aurora", "Rua A, 1", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
        supervisor = saveUser(Role.SUPERVISOR);
        promoter = saveUser(Role.PROMOTER);
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldCancelFutureVisitAndShowReason() {
        UUID id = saveVisit(calendar.today().plusDays(5));

        assertClosed(patch(supervisor, id, "cancel", REASON), id, "CANCELED", "Loja em reforma");
    }

    @Test
    void shouldMissVisitWithReason() {
        UUID id = saveVisit(calendar.today().minusDays(1));

        assertClosed(patch(supervisor, id, "miss", REASON), id, "MISSED", "Loja em reforma");
    }

    /** Quem cancela pode não ser quem agendou. */
    @Test
    void shouldRecordWhoCanceledAndNotWhoScheduled() {
        UUID id = saveVisit(calendar.today());
        User other = saveUser(Role.SUPERVISOR);

        MvcTestResult result = patch(other, id, "cancel", REASON);

        assertThat(result).bodyJson().extractingPath("$.dismissal.byId").isEqualTo(other.getId().toString());
        assertThat(result).bodyJson().extractingPath("$.supervisor.id").isEqualTo(supervisor.getId().toString());
    }

    /** Visitas canceladas ou não realizadas antes da migration V13. */
    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = {"CANCELED", "MISSED"})
    void shouldShowOldVisitWithoutTimeAndAuthor(VisitStatus status) {
        UUID id = saveVisit(calendar.today());
        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update(
                "UPDATE visits SET status = ?, status_reason = 'Antiga' WHERE id = ?", status.name(), id));

        assertThat(mvc.get().uri(VISITS + id).header(HttpHeaders.AUTHORIZATION, bearer(promoter))).hasStatusOk()
                .bodyJson().extractingPath("$.dismissal").isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"reason\": null}"})
    void shouldMissVisitOfTodayWithoutReason(String body) {
        UUID id = saveVisit(calendar.today());

        assertClosed(patch(supervisor, id, "miss", body), id, "MISSED", null);
    }

    @Test
    void shouldReturnUnprocessableWhenMissingVisitBeforeScheduledDate() {
        // Dois dias: continua no futuro mesmo que o teste atravesse a meia-noite
        UUID id = saveVisit(calendar.today().plusDays(2));

        assertRejected(patch(supervisor, id, "miss", ""), id, VisitStatus.SCHEDULED,
                "A visita só pode ser marcada como não realizada a partir da data agendada.");
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "SCHEDULED", mode = EnumSource.Mode.EXCLUDE)
    void shouldReturnUnprocessableWhenVisitWasAlreadyStartedOrClosed(VisitStatus status) {
        UUID id = saveVisit(calendar.today());
        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update(
                "UPDATE visits SET status = ?, status_reason = 'Original' WHERE id = ?", status.name(), id));

        assertRejected(patch(supervisor, id, "cancel", REASON), id, status,
                "Só é possível cancelar uma visita agendada e ainda não iniciada.");
        assertRejected(patch(supervisor, id, "miss", REASON), id, status,
                "Só é possível marcar como não realizada uma visita agendada e ainda não iniciada.");
        assertThat(visitRepository.findById(id).orElseThrow().getStatusReason()).isEqualTo("Original");
    }

    @Test
    void shouldLimitReasonTo200Characters() {
        UUID id = saveVisit(calendar.today());
        for (String action : List.of("cancel", "miss")) {
            assertReasonError(patch(supervisor, id, action, "{\"reason\": \"" + "a".repeat(201) + "\"}"));
        }

        assertThat(patch(supervisor, id, "cancel", "{\"reason\": \"" + "ã".repeat(200) + "\"}")).hasStatusOk();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "cancel | {}", "cancel | {\"reason\": null}", "cancel | {\"reason\": \" \"}", "cancel | {\"reason\": \"a\\u0000b\"}",
        "miss   | {\"reason\": \" \"}", "miss | {\"reason\": \"a\\u0000b\"}"
    })
    void shouldReturnBadRequestWhenReasonIsInvalid(String action, String body) {
        assertReasonError(patch(supervisor, saveVisit(calendar.today()), action, body));
    }

    @Test
    void shouldRequireBodyToCancel() {
        assertThat(patch(supervisor, saveVisit(calendar.today()), "cancel", "")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "miss"})
    void shouldAllowOnlySupervisorAndReturnNotFoundForUnknownVisit(String action) {
        UUID id = saveVisit(calendar.today());

        assertThat(patch(promoter, id, action, REASON)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(patch(saveUser(Role.ADMIN), id, action, REASON)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri(VISITS + id + "/" + action)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(patch(supervisor, UUID.randomUUID(), action, REASON)).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Visita não encontrada.");
    }

    /** A outra alteração segura a linha até o cancelamento já ter lido a versão antiga e esperar para gravar. */
    @Test
    void shouldReturnConflictWhenVisitStartsWhileBeingCanceled() {
        UUID id = saveVisit(calendar.today());

        CompletableFuture<MvcTestResult> cancellation = transactionTemplate.execute(_ -> {
            jdbcTemplate.update("UPDATE visits SET status = 'IN_PROGRESS', version = version + 1 WHERE id = ?", id);
            CompletableFuture<MvcTestResult> request =
                    CompletableFuture.supplyAsync(() -> patch(supervisor, id, "cancel", REASON));
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });

        assertThat(cancellation.orTimeout(10, TimeUnit.SECONDS).join()).hasStatus(HttpStatus.CONFLICT);
        assertThat(visitRepository.findById(id).orElseThrow().getStatus()).isEqualTo(VisitStatus.IN_PROGRESS);
    }

    private UUID saveVisit(LocalDate date) {
        return visitRepository.saveAndFlush(
                Visit.schedule(store, promoter, supervisor, date, null, List.of("Fotografar"), date, NOW)).getId();
    }

    private User saveUser(Role role) {
        return userRepository.saveAndFlush(
                User.create("Pessoa", UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private MvcTestResult patch(User actor, UUID id, String action, String body) {
        return mvc.patch().uri(VISITS + id + "/" + action).header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private String bearer(User user) {
        return "Bearer " + tokenService.issue(user).accessToken();
    }

    private void assertClosed(MvcTestResult response, UUID id, String status, String reason) {
        MvcTestResult found = mvc.get().uri(VISITS + id).header(HttpHeaders.AUTHORIZATION, bearer(promoter)).exchange();
        for (MvcTestResult result : List.of(response, found)) {
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status);
            assertThat(result).bodyJson().extractingPath("$.statusReason").isEqualTo(reason);
            assertThat(result).bodyJson().extractingPath("$.checklist.length()").isEqualTo(1);
            assertThat(result).bodyJson().extractingPath("$.dismissal.byId").isEqualTo(supervisor.getId().toString());
            assertThat(result).bodyJson().extractingPath("$.dismissal.at").asString()
                    .satisfies(at -> assertThat(Instant.parse(at)).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES)));
        }
    }

    private void assertRejected(MvcTestResult result, UUID id, VisitStatus unchanged, String detail) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .bodyJson().extractingPath("$.detail").isEqualTo(detail);
        assertThat(visitRepository.findById(id).orElseThrow().getStatus()).isEqualTo(unchanged);
    }

    private static void assertReasonError(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsOnly("reason");
    }
}
