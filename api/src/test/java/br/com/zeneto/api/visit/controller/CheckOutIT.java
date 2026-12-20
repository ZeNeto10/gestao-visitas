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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class CheckOutIT {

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
    void shouldCompleteVisitShowingPendingItemsInDetailsAndListing() {
        Instant before = Instant.now();

        MvcTestResult response = checkOut(promoter,
                "{\"latitude\": 10, \"longitude\": 20, \"accuracy\": 5000}");

        for (MvcTestResult result : List.of(response, get("/" + visitId))) {
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("COMPLETED");
            assertThat(result).bodyJson().extractingPath("$.completedWithPendingItems").isEqualTo(true);
            assertThat(result).bodyJson().extractingPath("$.pendingItemsCount").isEqualTo(3);
            // Longe da loja: a localização é só auditoria
            assertThat(result).bodyJson().extractingPath("$.checkOut.latitude").isEqualTo(10.0);
            assertThat(result).bodyJson().extractingPath("$.checkOut.accuracy").isEqualTo(5000.0);
        }
        assertThat(get("")).bodyJson().extractingPath("$.content[0].completedWithPendingItems").isEqualTo(true);
        assertThat(get("")).bodyJson().extractingPath("$.content[0].pendingItemsCount").isEqualTo(3);
        assertThat(visitRepository.findById(visitId).orElseThrow().getCheckOutAt())
                .isBetween(before.minusMillis(1), Instant.now());
        assertThat(storedPendingFlag()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"latitude\": null, \"longitude\": null}"})
    void shouldCompleteVisitWithoutLocationNorPendingItems(String body) {
        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update("UPDATE checklist_items SET done = TRUE"));

        MvcTestResult result = checkOut(promoter, body);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.checkOut.latitude").isNull();
        assertThat(result).bodyJson().extractingPath("$.completedWithPendingItems").isEqualTo(false);
        assertThat(result).bodyJson().extractingPath("$.pendingItemsCount").isEqualTo(0);
        assertThat(storedPendingFlag()).isFalse();
    }

    @Test
    void shouldNotInformPendingItemsBeforeCompletion() {
        assertThat(get("/" + visitId)).bodyJson().extractingPath("$.completedWithPendingItems").isNull();
        assertThat(get("/" + visitId)).bodyJson().extractingPath("$.checkOut").isNull();
        assertThat(get("")).bodyJson().extractingPath("$.content[0].pendingItemsCount").isNull();
        assertThat(storedPendingFlag()).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{\"latitude\": 91, \"longitude\": -181}                  | latitude,longitude",
        "{\"latitude\": 10}                                       | longitude",
        "{\"longitude\": 10}                                      | latitude",
        "{\"latitude\": 0, \"longitude\": 0, \"accuracy\": -1}    | accuracy",
        "{\"latitude\": 0, \"longitude\": 0, \"accuracy\": 100001} | accuracy",
        "{\"latitude\": \"aqui\", \"longitude\": 0}               | latitude"
    })
    void shouldReturnBadRequestWhenLocationIsInvalid(String body, String fields) {
        assertThat(checkOut(promoter, body)).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly((Object[]) fields.split(","));
        assertThat(visitRepository.findById(visitId).orElseThrow().getStatus()).isEqualTo(VisitStatus.IN_PROGRESS);
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
    void shouldReturnUnprocessableWhenVisitIsNotInProgress(VisitStatus status) {
        updateStatus(status);

        assertNotInProgress(checkOut(promoter, ""));
    }

    @Test
    void shouldAllowOnlyActivePromoterOfTheVisit() {
        assertThat(checkOut(saveUser(Role.PROMOTER), "")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(checkOut(supervisor, "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(checkOut(saveUser(Role.ADMIN), "")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri("/api/v1/visits/" + visitId + "/check-out")).hasStatus(HttpStatus.UNAUTHORIZED);

        promoter.deactivate();
        userRepository.saveAndFlush(promoter);
        assertThat(checkOut(promoter, "")).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.detail").isEqualTo("Seu usuário não está mais ativo como promotor.");
    }

    @Test
    void shouldAllowAnotherVisitInProgressAfterCheckOut() {
        assertThat(checkOut(promoter, "")).hasStatusOk();

        store = storeRepository.saveAndFlush(Store.create("Boreal", "Rua B, 2", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
        assertThat(saveVisitInProgress(promoter).getStatus()).isEqualTo(VisitStatus.IN_PROGRESS);
    }

    @Test
    void shouldCompleteOnlyOnceWhenTwoCheckOutsArriveTogether() {
        CompletableFuture<MvcTestResult> second = transactionTemplate.execute(_ -> {
            assertThat(checkOut(promoter, "")).hasStatusOk();
            visitRepository.flush();
            CompletableFuture<MvcTestResult> request = CompletableFuture.supplyAsync(() -> checkOut(promoter, ""));
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });

        assertNotInProgress(second.orTimeout(10, TimeUnit.SECONDS).join());
    }

    private MvcTestResult checkOut(User actor, String body) {
        return mvc.patch().uri("/api/v1/visits/" + visitId + "/check-out")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(actor).accessToken())
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private MvcTestResult get(String path) {
        return mvc.get().uri("/api/v1/visits" + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(supervisor).accessToken()).exchange();
    }

    private Boolean storedPendingFlag() {
        return jdbcTemplate.queryForObject("SELECT completed_with_pending_items FROM visits WHERE id = ?",
                Boolean.class, visitId);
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

    private static void assertNotInProgress(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT).bodyJson().extractingPath("$.detail")
                .isEqualTo("Só é possível fazer check-out de uma visita em andamento.");
    }
}
