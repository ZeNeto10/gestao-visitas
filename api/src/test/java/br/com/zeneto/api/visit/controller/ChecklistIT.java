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
import br.com.zeneto.api.visit.domain.ChecklistItem;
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
class ChecklistIT {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);
    private static final String DONE = "{\"done\": true}";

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
    private List<UUID> items;

    @BeforeEach
    void setUp() {
        cleanUp();
        store = storeRepository.saveAndFlush(Store.create("Aurora", "Rua A, 1", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
        supervisor = saveUser(Role.SUPERVISOR);
        promoter = saveUser(Role.PROMOTER);
        Visit visit = saveVisitInProgress(promoter);
        visitId = visit.getId();
        items = visit.getChecklist().stream().map(ChecklistItem::getId).toList();
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldMarkAndUnmarkItemKeepingOrderAndIncrementingVersion() {
        long version = version();

        assertDone(mark(promoter, items.get(1), DONE), false, true, false);
        assertThat(version()).isEqualTo(version + 1);

        assertDone(mark(promoter, items.get(1), DONE), false, true, false);
        assertThat(version()).as("repetir o mesmo valor não altera a visita").isEqualTo(version + 1);

        assertDone(mark(promoter, items.get(1), "{\"done\": false}"), false, false, false);
        assertThat(version()).isEqualTo(version + 2);
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
    void shouldReturnUnprocessableWhenVisitIsNotInProgress(VisitStatus status) {
        updateStatus(status);

        assertLocked(mark(promoter, items.getFirst(), DONE));
    }

    @Test
    void shouldReturnNotFoundWhenVisitOrItemIsNotOfThePromoter() {
        User other = saveUser(Role.PROMOTER);
        UUID itemOfOtherVisit = saveVisitInProgress(other).getChecklist().getFirst().getId();

        assertNotFound(mark(other, items.getFirst(), DONE), "Visita não encontrada.");
        assertNotFound(mark(promoter, itemOfOtherVisit, DONE), "Item do checklist não encontrado.");
        assertNotFound(mark(promoter, UUID.randomUUID(), DONE), "Item do checklist não encontrado.");
        visitId = UUID.randomUUID();
        assertNotFound(mark(promoter, items.getFirst(), DONE), "Visita não encontrada.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"done\": null}", "{\"done\": \"talvez\"}"})
    void shouldReturnBadRequestWhenDoneIsMissingOrInvalid(String body) {
        assertThat(mark(promoter, items.getFirst(), body)).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("done");
    }

    @Test
    void shouldAllowOnlyActivePromoter() {
        assertThat(mark(supervisor, items.getFirst(), DONE)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mark(saveUser(Role.ADMIN), items.getFirst(), DONE)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri(uri(items.getFirst()))).hasStatus(HttpStatus.UNAUTHORIZED);

        promoter.deactivate();
        userRepository.saveAndFlush(promoter);
        assertThat(mark(promoter, items.getFirst(), DONE)).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.detail").isEqualTo("Seu usuário não está mais ativo como promotor.");
    }

    // ---------------------------------------------------------------- concorrência

    @Test
    void shouldAcceptTwoItemsMarkedAtTheSameTime() {
        long version = version();

        MvcTestResult second = whileUncommitted(
                () -> assertThat(mark(promoter, items.get(0), DONE)).hasStatusOk(),
                () -> mark(promoter, items.get(2), DONE));

        assertDone(second, true, false, true);
        assertThat(version()).isEqualTo(version + 2);
    }

    @Test
    void shouldRejectItemMarkedWhileVisitIsBeingClosed() {
        MvcTestResult result = whileUncommitted(
                () -> {
                    assertThat(checkOut()).hasStatusOk();
                    visitRepository.flush();
                },
                () -> mark(promoter, items.getFirst(), DONE));

        assertLocked(result);
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM checklist_items WHERE done", Integer.class))
                .isZero();
    }

    @Test
    void shouldCountItemMarkedWhileCheckOutArrives() {
        MvcTestResult result = whileUncommitted(
                () -> assertThat(mark(promoter, items.getFirst(), DONE)).hasStatusOk(), this::checkOut);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
        assertThat(result).bodyJson().extractingPath("$.pendingItemsCount").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$.checklist[*].done").asArray()
                .containsExactly(true, false, false);
    }

    /** Só confirma {@code first} depois que {@code second}, em outra transação, estiver parada esperando. */
    private MvcTestResult whileUncommitted(Runnable first, Supplier<MvcTestResult> second) {
        CompletableFuture<MvcTestResult> pending = transactionTemplate.execute(_ -> {
            first.run();
            CompletableFuture<MvcTestResult> request = CompletableFuture.supplyAsync(second);
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });
        return pending.orTimeout(10, TimeUnit.SECONDS).join();
    }

    private MvcTestResult mark(User actor, UUID itemId, String body) {
        return mvc.patch().uri(uri(itemId))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(actor).accessToken())
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult checkOut() {
        return mvc.patch().uri("/api/v1/visits/" + visitId + "/check-out")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(promoter).accessToken()).exchange();
    }

    private String uri(UUID itemId) {
        return "/api/v1/visits/" + visitId + "/checklist/" + itemId;
    }

    private Visit saveVisitInProgress(User visitor) {
        Visit visit = Visit.schedule(store, visitor, supervisor, TODAY, null,
                List.of("Fotografar", "Repor", "Conferir"), TODAY, NOW);
        visit.checkIn(new CheckInLocation(-23.5, -46.6, null), 100, TODAY, NOW);
        return visitRepository.saveAndFlush(visit);
    }

    private User saveUser(Role role) {
        return userRepository.saveAndFlush(
                User.create("Pessoa", UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private void updateStatus(VisitStatus status) {
        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update(
                "UPDATE visits SET status = ?, status_reason = 'Teste' WHERE id = ?", status.name(), visitId));
    }

    private long version() {
        return jdbcTemplate.queryForObject("SELECT version FROM visits WHERE id = ?", Long.class, visitId);
    }

    private static void assertDone(MvcTestResult result, Boolean... expected) {
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.checklist[*].description").asArray()
                .containsExactly("Fotografar", "Repor", "Conferir");
        assertThat(result).bodyJson().extractingPath("$.checklist[*].done").asArray()
                .containsExactly((Object[]) expected);
    }

    private static void assertLocked(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT).bodyJson().extractingPath("$.detail")
                .isEqualTo("Só é possível alterar o checklist de uma visita em andamento.");
    }

    private static void assertNotFound(MvcTestResult result, String detail) {
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo(detail);
    }
}
