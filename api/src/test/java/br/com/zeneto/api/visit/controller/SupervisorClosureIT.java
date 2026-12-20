package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.DatabaseLocks;
import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.CheckInLocation;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.repository.VisitRepository;
import java.time.Instant;
import java.time.LocalDate;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class SupervisorClosureIT {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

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
    private UUID visitId;

    @BeforeEach
    void setUp() {
        cleanUp();
        store = storeRepository.saveAndFlush(Store.create("Aurora", "Rua A, 1", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
        supervisor = saveUser(Role.SUPERVISOR);
        promoter = saveUser(Role.PROMOTER);
        visitId = saveVisitInProgress(promoter).getId();
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldCloseForgottenVisitShowingWhoAndWhen() {
        User another = saveUser("Carla", Role.SUPERVISOR);
        Instant before = Instant.now();

        MvcTestResult response = close(another, "{\"reason\": \" Check-out esquecido \"}");

        for (MvcTestResult result : List.of(response, get("/" + visitId))) {
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
            assertThat(result).bodyJson().extractingPath("$.closedBySupervisor").isEqualTo(true);
            assertThat(result).bodyJson().extractingPath("$.closure.by.name").isEqualTo("Carla");
            assertThat(result).bodyJson().extractingPath("$.supervisor.name").isEqualTo("Pessoa");
            assertThat(result).bodyJson().extractingPath("$.statusReason").isEqualTo("Check-out esquecido");
            assertThat(result).bodyJson().extractingPath("$.checkOut").isNull();
            assertThat(result).bodyJson().extractingPath("$.pendingItemsCount").isEqualTo(3);
        }
        assertThat(get("")).bodyJson().extractingPath("$.content[0].closedBySupervisor").isEqualTo(true);
        assertThat(visitRepository.findById(visitId).orElseThrow().getClosedAt())
                .isBetween(before.minusMillis(1), Instant.now());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}"})
    void shouldCloseWithoutReason(String body) {
        assertThat(close(supervisor, body)).hasStatusOk().bodyJson().extractingPath("$.statusReason").isNull();
    }

    @Test
    void shouldLetPromoterStartAnotherVisitAfterClosure() {
        assertThat(get("/" + visitId)).bodyJson().extractingPath("$.closedBySupervisor").isEqualTo(false);
        assertThat(get("/" + visitId)).bodyJson().extractingPath("$.closure").isNull();
        assertThat(close(supervisor, "")).hasStatusOk();

        store = storeRepository.saveAndFlush(Store.create("Boreal", "Rua B, 2", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
        assertThat(saveVisitInProgress(promoter).getStatus()).isEqualTo(VisitStatus.IN_PROGRESS);
    }

    /** Sem isso, a visita de um promotor desativado durante o trabalho ficaria em andamento para sempre. */
    @Test
    void shouldCloseVisitOfDeactivatedPromoter() {
        promoter.deactivate();
        userRepository.saveAndFlush(promoter);

        assertThat(close(supervisor, "")).hasStatusOk();
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
    void shouldReturnUnprocessableWhenVisitIsNotInProgress(VisitStatus status) {
        updateStatus(status);

        assertNotInProgress(close(supervisor, ""));
    }

    @Test
    void shouldReturnBadRequestWhenReasonIsInvalid() {
        for (String reason : List.of(" ", "a".repeat(201), "a\\u0000b")) {
            assertThat(close(supervisor, "{\"reason\": \"" + reason + "\"}")).hasStatus(HttpStatus.BAD_REQUEST)
                    .bodyJson().extractingPath("$.errors[*].field").asArray().containsOnly("reason");
        }
    }

    @Test
    void shouldAllowOnlySupervisorAndReturnNotFoundForUnknownVisit() {
        assertThat(close(promoter, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(close(saveUser(Role.ADMIN), "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri("/api/v1/visits/" + visitId + "/close")).hasStatus(HttpStatus.UNAUTHORIZED);
        visitId = UUID.randomUUID();
        assertThat(close(supervisor, "")).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Visita não encontrada.");
    }

    // ---------------------------------------------------------------- concorrência

    @Test
    void shouldKeepCheckOutWhenClosureArrivesDuringIt() {
        assertNotInProgress(whileUncommitted(this::checkOut, () -> close(supervisor, "")));

        assertThat(get("/" + visitId)).bodyJson().extractingPath("$.closedBySupervisor").isEqualTo(false);
    }

    @Test
    void shouldRejectCheckOutThatArrivesDuringClosure() {
        assertThat(whileUncommitted(() -> close(supervisor, ""), this::checkOut))
                .hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);

        assertThat(get("/" + visitId)).bodyJson().extractingPath("$.checkOut").isNull();
    }

    /** Só confirma {@code first} depois que {@code second}, em outra transação, estiver parada esperando. */
    private MvcTestResult whileUncommitted(Supplier<MvcTestResult> first, Supplier<MvcTestResult> second) {
        CompletableFuture<MvcTestResult> pending = transactionTemplate.execute(_ -> {
            assertThat(first.get()).hasStatusOk();
            visitRepository.flush();
            CompletableFuture<MvcTestResult> request = CompletableFuture.supplyAsync(second);
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });
        return pending.orTimeout(10, TimeUnit.SECONDS).join();
    }

    private MvcTestResult close(User actor, String body) {
        return patch(actor, "close", body);
    }

    private MvcTestResult checkOut() {
        return patch(promoter, "check-out", "");
    }

    private MvcTestResult patch(User actor, String action, String body) {
        return mvc.patch().uri("/api/v1/visits/" + visitId + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(actor).accessToken())
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri("/api/v1/visits" + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(supervisor).accessToken()).exchange();
    }

    private Visit saveVisitInProgress(User visitor) {
        Visit visit = Visit.schedule(store, visitor, supervisor, TODAY, null,
                List.of("Fotografar", "Repor", "Conferir"), TODAY, NOW);
        visit.checkIn(new CheckInLocation(-23.5, -46.6, null), 100, TODAY, NOW);
        return visitRepository.saveAndFlush(visit);
    }

    private User saveUser(Role role) {
        return saveUser("Pessoa", role);
    }

    private User saveUser(String name, Role role) {
        return userRepository.saveAndFlush(
                User.create(name, UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private void updateStatus(VisitStatus status) {
        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update(
                "UPDATE visits SET status = ?, status_reason = 'Teste' WHERE id = ?", status.name(), visitId));
    }

    private static void assertNotInProgress(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT).bodyJson().extractingPath("$.detail")
                .isEqualTo("Só é possível encerrar uma visita em andamento.");
    }
}
