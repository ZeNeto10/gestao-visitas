package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import br.com.zeneto.api.DatabaseLocks;
import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.store.service.StoreVisitCanceler;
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
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

/** Cancelamento automático ao desativar loja ou promotor, ou ao mudar o perfil do promotor. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AutomaticCancellationIT {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final String STORE_REASON = "Cancelamento automático: loja desativada";
    private static final String PROMOTER_REASON = "Cancelamento automático: promotor desativado";

    /** Ações que cancelam as visitas de {@code store} e {@code promoter}. */
    enum Trigger {
        STORE_DEACTIVATION(STORE_REASON),
        PROMOTER_DEACTIVATION(PROMOTER_REASON),
        ROLE_CHANGE(PROMOTER_REASON);

        private final String reason;

        Trigger(String reason) {
            this.reason = reason;
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private VisitRepository visitRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoreVisitCanceler storeVisitCanceler;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private OperationCalendar calendar;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Store store;
    private User admin;
    private User supervisor;
    private User promoter;
    private LocalDate today;

    @BeforeEach
    void setUp() {
        cleanUp();
        store = saveStore();
        admin = saveUser(Role.ADMIN);
        supervisor = saveUser(Role.SUPERVISOR);
        promoter = saveUser(Role.PROMOTER);
        today = calendar.today();
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @ParameterizedTest
    @EnumSource(Trigger.class)
    void shouldCancelOnlyScheduledVisitsFromTodayOn(Trigger trigger) {
        // Amanhã, e não hoje, para o resultado não depender de o teste atravessar a meia-noite
        UUID tomorrow = saveVisit(store, promoter, today.plusDays(1), VisitStatus.SCHEDULED);
        UUID future = saveVisit(store, promoter, today.plusDays(30), VisitStatus.SCHEDULED);
        UUID overdue = saveVisit(store, promoter, today.minusDays(1), VisitStatus.SCHEDULED);
        UUID inProgress = saveVisit(store, promoter, today.plusDays(2), VisitStatus.IN_PROGRESS);
        UUID completed = saveVisit(store, promoter, today.plusDays(3), VisitStatus.COMPLETED);
        UUID missed = saveVisit(store, promoter, today.plusDays(4), VisitStatus.MISSED);
        UUID manual = saveVisit(store, promoter, today.plusDays(5), VisitStatus.CANCELED);
        UUID unrelated = saveVisit(saveStore(), saveUser(Role.PROMOTER), today.plusDays(1), VisitStatus.SCHEDULED);

        assertCanceledVisits(run(trigger), 2);

        for (UUID id : List.of(tomorrow, future)) {
            assertVisit(id, VisitStatus.CANCELED, trigger.reason);
            assertThat(visitRepository.findById(id).orElseThrow()).satisfies(visit -> {
                assertThat(visit.getDismissedAt()).isCloseTo(Instant.now(), within(1, ChronoUnit.MINUTES));
                assertThat(visit.getDismissedById()).as("cancelamento automático não tem autor").isNull();
            });
        }
        assertVisit(overdue, VisitStatus.SCHEDULED, null);
        assertVisit(inProgress, VisitStatus.IN_PROGRESS, null);
        assertVisit(completed, VisitStatus.COMPLETED, null);
        assertVisit(missed, VisitStatus.MISSED, null);
        assertVisit(manual, VisitStatus.CANCELED, "Manual");
        assertVisit(unrelated, VisitStatus.SCHEDULED, null);
        // Repetir não cancela de novo
        assertCanceledVisits(run(trigger), 0);
    }

    @Test
    void shouldShowAutomaticCancellationWithTimeButWithoutAuthor() {
        UUID id = saveVisit(store, promoter, today.plusDays(1), VisitStatus.SCHEDULED);
        run(Trigger.STORE_DEACTIVATION);

        MvcTestResult result = mvc.get().uri("/api/v1/visits/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer(supervisor)).exchange();

        assertThat(result).bodyJson().extractingPath("$.dismissal.at").isNotNull();
        assertThat(result).bodyJson().extractingPath("$.dismissal.byId").isNull();
    }

    @Test
    void shouldCancelVisitOfToday() {
        UUID id = saveVisit(store, promoter, today, VisitStatus.SCHEDULED);

        assertCanceledVisits(run(Trigger.STORE_DEACTIVATION), 1);

        assertVisit(id, VisitStatus.CANCELED, STORE_REASON);
    }

    @Test
    void shouldNotRestoreVisitsWhenStoreAndPromoterAreActivatedAgain() {
        UUID ofStore = saveVisit(store, promoter, today.plusDays(1), VisitStatus.SCHEDULED);
        run(Trigger.STORE_DEACTIVATION);
        UUID ofPromoter = saveVisit(saveStore(), promoter, today.plusDays(1), VisitStatus.SCHEDULED);
        run(Trigger.PROMOTER_DEACTIVATION);

        assertThat(patch(supervisor, "/stores/" + store.getId() + "/activate", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(patch(admin, "/users/" + promoter.getId() + "/activate", "")).hasStatus(HttpStatus.NO_CONTENT);

        assertVisit(ofStore, VisitStatus.CANCELED, STORE_REASON);
        assertVisit(ofPromoter, VisitStatus.CANCELED, PROMOTER_REASON);
    }

    /** O banco recusa o cancelamento de uma das visitas: nem a desativação nem os outros cancelamentos ficam. */
    @ParameterizedTest
    @EnumSource(Trigger.class)
    void shouldChangeNothingWhenOneCancellationFails(Trigger trigger) {
        UUID first = saveVisit(store, promoter, today.plusDays(1), VisitStatus.SCHEDULED);
        UUID failing = saveVisit(store, promoter, today.plusDays(2), VisitStatus.SCHEDULED);
        execute("ALTER TABLE visits ADD CONSTRAINT ck_test_failure CHECK (id <> '%s' OR status <> 'CANCELED')"
                .formatted(failing));
        try {
            assertThat(run(trigger)).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        } finally {
            execute("ALTER TABLE visits DROP CONSTRAINT ck_test_failure");
        }

        assertThat(storeRepository.findById(store.getId()).orElseThrow().isActive()).isTrue();
        assertThat(userRepository.findById(promoter.getId()).orElseThrow())
                .extracting(User::isActive, User::getRole).containsExactly(true, Role.PROMOTER);
        assertVisit(first, VisitStatus.SCHEDULED, null);
        assertVisit(failing, VisitStatus.SCHEDULED, null);
    }

    @Test
    void shouldRefuseToCancelOutsideTheTransactionOfTheDeactivation() {
        UUID storeId = store.getId();

        assertThatThrownBy(() -> storeVisitCanceler.cancelFutureVisitsOfStore(storeId))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    // ---------------------------------------------------------------- agendamento simultâneo

    @ParameterizedTest
    @EnumSource(Trigger.class)
    void shouldCancelVisitBeingScheduledWhenDeactivationArrives(Trigger trigger) {
        MvcTestResult deactivation = whileUncommitted(this::schedule, HttpStatus.CREATED, () -> run(trigger));

        assertCanceledVisits(deactivation, 1);
        assertThat(visitRepository.findAll()).singleElement()
                .extracting(Visit::getStatus, Visit::getStatusReason)
                .containsExactly(VisitStatus.CANCELED, trigger.reason);
    }

    @ParameterizedTest
    @EnumSource(Trigger.class)
    void shouldRejectSchedulingThatArrivesDuringDeactivation(Trigger trigger) {
        MvcTestResult scheduling = whileUncommitted(() -> run(trigger), HttpStatus.OK, this::schedule);

        assertThat(scheduling).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(visitRepository.count()).isZero();
    }

    /** Loja e promotor desativados ao mesmo tempo: cada visita é cancelada e contada uma única vez. */
    @Test
    void shouldCancelEachVisitOnceWhenStoreAndPromoterAreDeactivatedTogether() {
        saveVisit(store, promoter, today.plusDays(1), VisitStatus.SCHEDULED);
        saveVisit(store, promoter, today.plusDays(2), VisitStatus.SCHEDULED);

        MvcTestResult second = whileUncommitted(() -> run(Trigger.STORE_DEACTIVATION), HttpStatus.OK,
                () -> run(Trigger.PROMOTER_DEACTIVATION));

        assertCanceledVisits(second, 0);
        assertThat(visitRepository.findAll()).extracting(Visit::getStatusReason).containsOnly(STORE_REASON);
    }

    /**
     * Executa {@code first}, e só confirma a transação dela depois que {@code second}, em outra transação, estiver
     * parada esperando.
     */
    private MvcTestResult whileUncommitted(Supplier<MvcTestResult> first, HttpStatus firstStatus,
            Supplier<MvcTestResult> second) {
        CompletableFuture<MvcTestResult> pending = transactionTemplate.execute(_ -> {
            assertThat(first.get()).hasStatus(firstStatus);
            visitRepository.flush();
            CompletableFuture<MvcTestResult> request = CompletableFuture.supplyAsync(second);
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });
        return pending.orTimeout(10, TimeUnit.SECONDS).join();
    }

    private MvcTestResult run(Trigger trigger) {
        return switch (trigger) {
            case STORE_DEACTIVATION -> patch(supervisor, "/stores/" + store.getId() + "/deactivate", "");
            case PROMOTER_DEACTIVATION -> patch(admin, "/users/" + promoter.getId() + "/deactivate", "");
            case ROLE_CHANGE -> patch(admin, "/users/" + promoter.getId(), "{\"role\": \"SUPERVISOR\"}");
        };
    }

    private MvcTestResult schedule() {
        return mvc.post().uri("/api/v1/visits").header(HttpHeaders.AUTHORIZATION, bearer(supervisor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\": \"%s\", \"promoterId\": \"%s\", \"scheduledDate\": \"%s\"}"
                        .formatted(store.getId(), promoter.getId(), today.plusDays(7)))
                .exchange();
    }

    private MvcTestResult patch(User actor, String path, String body) {
        return mvc.patch().uri("/api/v1" + path).header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private String bearer(User user) {
        return "Bearer " + tokenService.issue(user).accessToken();
    }

    private UUID saveVisit(Store visited, User visitor, LocalDate date, VisitStatus status) {
        UUID id = visitRepository.saveAndFlush(
                Visit.schedule(visited, visitor, supervisor, date, null, List.of("Fotografar"), date, NOW)).getId();
        if (status != VisitStatus.SCHEDULED) {
            execute("UPDATE visits SET status = '%s', status_reason = %s WHERE id = '%s'"
                    .formatted(status, status == VisitStatus.CANCELED ? "'Manual'" : "NULL", id));
        }
        return id;
    }

    private void execute(String sql) {
        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.execute(sql));
    }

    private Store saveStore() {
        return storeRepository.saveAndFlush(Store.create("Aurora", "Rua A, 1", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
    }

    private User saveUser(Role role) {
        return userRepository.saveAndFlush(
                User.create("Pessoa", UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private void assertVisit(UUID id, VisitStatus status, String reason) {
        assertThat(visitRepository.findById(id).orElseThrow())
                .extracting(Visit::getStatus, Visit::getStatusReason).containsExactly(status, reason);
    }

    private static void assertCanceledVisits(MvcTestResult result, int expected) {
        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.canceledVisits").isEqualTo(expected);
    }
}
