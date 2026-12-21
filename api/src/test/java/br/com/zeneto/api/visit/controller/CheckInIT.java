package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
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
class CheckInIT {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final double LATITUDE = -23.5;
    private static final double LONGITUDE = -46.6;
    private static final double METERS_PER_DEGREE = 111_194.93;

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
        store = saveStore(null);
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
    void shouldStartVisitWhenPromoterIsFiftyMetersAway() {
        UUID id = saveVisit(store);
        Instant before = Instant.now();

        MvcTestResult response = checkIn(promoter, id, location(50, ", \"accuracy\": 12.5"));

        MvcTestResult found = mvc.get().uri("/api/v1/visits/" + id)
                .header(HttpHeaders.AUTHORIZATION, bearer(supervisor)).exchange();
        for (MvcTestResult result : List.of(response, found)) {
            assertThat(result).hasStatusOk();
            assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("IN_PROGRESS");
            assertThat(result).bodyJson().extractingPath("$.checkIn.longitude").isEqualTo(LONGITUDE);
            assertThat(result).bodyJson().extractingPath("$.checkIn.accuracy").isEqualTo(12.5);
        }
        assertThat(visitRepository.findById(id).orElseThrow().getCheckInAt())
                .isBetween(before.minusMillis(1), Instant.now());
    }

    @Test
    void shouldReturnUnprocessableInformingDistanceWhenOutsideRadius() {
        UUID id = saveVisit(store);

        // 499,5 m: a distância é arredondada para cima
        assertBusinessRule(checkIn(promoter, id, location(499.5, "")),
                "Você está a 500 m da loja. O check-in só é permitido a até 100 m de distância.");
        assertStatus(id, VisitStatus.SCHEDULED);
    }

    @Test
    void shouldUseRadiusOfTheStoreIgnoringAccuracy() {
        UUID wide = saveVisit(saveStore(600));

        assertThat(checkIn(promoter, wide, location(500, ""))).hasStatusOk()
                .bodyJson().extractingPath("$.checkIn.accuracy").isNull();

        UUID narrow = saveVisit(saveStore(50));
        assertBusinessRule(checkIn(promoter, narrow, location(79.5, ", \"accuracy\": 5000")),
                "Você está a 80 m da loja. O check-in só é permitido a até 50 m de distância.");
    }

    @Test
    void shouldKeepDistanceAndRadiusOfTheCheckInAfterTheStoreChanges() {
        Store wide = saveStore(600);
        UUID id = saveVisit(wide);

        assertThat(checkIn(promoter, id, location(449.5, ""))).hasStatusOk()
                .bodyJson().extractingPath("$.checkIn").asMap()
                .containsEntry("distanceMeters", 450).containsEntry("radiusMeters", 600);

        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update(
                "UPDATE stores SET latitude = latitude + 1, check_in_radius_meters = 50 WHERE id = ?", wide.getId()));
        assertThat(detail(id)).bodyJson().extractingPath("$.checkIn").asMap()
                .containsEntry("distanceMeters", 450).containsEntry("radiusMeters", 600);
    }

    @Test
    void shouldShowCheckInWithoutDistanceWhenItStartedBeforeTheDistanceWasRecorded() {
        UUID id = saveVisit(store);
        assertThat(checkIn(promoter, id, location(50, ""))).hasStatusOk()
                .bodyJson().extractingPath("$.checkIn.radiusMeters").isEqualTo(100);

        transactionTemplate.executeWithoutResult(_ -> jdbcTemplate.update(
                "UPDATE visits SET check_in_distance_meters = NULL, check_in_radius_meters = NULL WHERE id = ?", id));

        assertThat(detail(id)).bodyJson().extractingPath("$.checkIn").asMap()
                .containsEntry("distanceMeters", null).containsEntry("radiusMeters", null)
                .containsEntry("longitude", LONGITUDE);
    }

    @Test
    void shouldRequireDistanceAndRadiusTogetherInTheDatabase() {
        UUID id = saveVisit(store);
        assertThat(checkIn(promoter, id, location(50, ""))).hasStatusOk();

        for (String change : List.of("check_in_radius_meters = NULL", "check_in_distance_meters = -1",
                "check_in_radius_meters = 0")) {
            assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(_ ->
                    jdbcTemplate.update("UPDATE visits SET " + change + " WHERE id = ?", id)))
                    .as(change).isInstanceOf(DataIntegrityViolationException.class)
                    .hasMessageContaining("ck_visits_check_in_distance");
        }
    }

    @Test
    void shouldRejectSecondVisitInProgressAndRepeatedCheckIn() {
        UUID first = saveVisit(store);
        UUID second = saveVisit(saveStore(null));
        assertThat(checkIn(promoter, first, location(0, ""))).hasStatusOk();

        assertBusinessRule(checkIn(promoter, second, location(0, "")),
                "Você já tem uma visita em andamento. Faça o check-out dela antes de iniciar outra.");
        assertBusinessRule(checkIn(promoter, first, location(0, "")),
                "Só é possível fazer check-in em uma visita agendada e ainda não iniciada.");
        assertStatus(second, VisitStatus.SCHEDULED);
    }

    @Test
    void shouldRejectCheckInBeforeScheduledDate() {
        UUID id = saveVisit(store, calendar.today().plusDays(2));

        assertBusinessRule(checkIn(promoter, id, location(0, "")), "O check-in só é permitido na data agendada.");
    }

    /** NaN não é nem maior que o mínimo nem menor que o máximo: aparece duas vezes. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "{}                                                          | latitude,longitude",
        "{\"latitude\": 91, \"longitude\": 181}                      | latitude,longitude",
        "{\"latitude\": \"NaN\", \"longitude\": 0}                   | latitude,latitude",
        "{\"latitude\": 0, \"longitude\": 0, \"accuracy\": -1}       | accuracy",
        "{\"latitude\": 0, \"longitude\": 0, \"accuracy\": 100001}   | accuracy",
        "{\"latitude\": 0, \"longitude\": 0, \"accuracy\": \"NaN\"}  | accuracy,accuracy",
        "{\"latitude\": 0, \"longitude\": 0, \"accuracy\": \"Infinity\"} | accuracy"
    })
    void shouldReturnBadRequestWhenLocationIsInvalid(String body, String fields) {
        MvcTestResult result = checkIn(promoter, saveVisit(store), body);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly((Object[]) fields.split(","));
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "SUPERVISOR"})
    void shouldAllowOnlyPromoter(Role role) {
        UUID id = saveVisit(store);

        assertThat(checkIn(saveUser(role), id, location(0, ""))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri("/api/v1/visits/" + id + "/check-in")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldReturnNotFoundForVisitOfAnotherPromoterOrUnknownVisit() {
        assertThat(checkIn(saveUser(Role.PROMOTER), saveVisit(store), location(0, ""))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(checkIn(promoter, UUID.randomUUID(), location(0, ""))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"active = FALSE", "role = 'SUPERVISOR'"})
    void shouldForbidPromoterDeactivatedOrWithNewRoleEvenWithValidToken(String change) {
        UUID id = saveVisit(store);
        String tokenIssuedBefore = bearer(promoter);
        transactionTemplate.executeWithoutResult(_ ->
                jdbcTemplate.update("UPDATE users SET " + change + " WHERE id = ?", promoter.getId()));

        assertThat(checkIn(tokenIssuedBefore, id, location(0, ""))).hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.detail").isEqualTo("Seu usuário não está mais ativo como promotor.");
        assertStatus(id, VisitStatus.SCHEDULED);
    }

    // ---------------------------------------------------------------- concorrência

    @Test
    void shouldStartOnlyOneOfTwoSimultaneousCheckIns() {
        UUID first = saveVisit(store);
        UUID second = saveVisit(saveStore(null));

        MvcTestResult result = whileUncommitted(() -> checkIn(promoter, first, location(0, "")),
                () -> checkIn(promoter, second, location(0, "")));

        assertBusinessRule(result,
                "Você já tem uma visita em andamento. Faça o check-out dela antes de iniciar outra.");
        assertStatus(first, VisitStatus.IN_PROGRESS);
        assertStatus(second, VisitStatus.SCHEDULED);
    }

    @Test
    void shouldForbidCheckInThatArrivesDuringPromoterDeactivation() {
        UUID id = saveVisit(store);

        MvcTestResult result = whileUncommitted(this::deactivatePromoter,
                () -> checkIn(promoter, id, location(0, "")));

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertStatus(id, VisitStatus.CANCELED);
    }

    @Test
    void shouldKeepVisitInProgressWhenPromoterIsDeactivatedDuringCheckIn() {
        UUID id = saveVisit(store);

        MvcTestResult result = whileUncommitted(() -> checkIn(promoter, id, location(0, "")),
                this::deactivatePromoter);

        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.canceledVisits").isEqualTo(0);
        assertStatus(id, VisitStatus.IN_PROGRESS);
    }

    @Test
    void shouldReturnConflictWhenStoreIsDeactivatedDuringCheckIn() {
        UUID id = saveVisit(store);

        MvcTestResult result = whileUncommitted(
                () -> patch(bearer(supervisor), "/stores/" + store.getId() + "/deactivate", ""),
                () -> checkIn(promoter, id, location(0, "")));

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertStatus(id, VisitStatus.CANCELED);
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

    private MvcTestResult deactivatePromoter() {
        return patch(bearer(saveUser(Role.ADMIN)), "/users/" + promoter.getId() + "/deactivate", "");
    }

    private MvcTestResult checkIn(User actor, UUID id, String body) {
        return checkIn(bearer(actor), id, body);
    }

    private MvcTestResult checkIn(String authorization, UUID id, String body) {
        return patch(authorization, "/visits/" + id + "/check-in", body);
    }

    private MvcTestResult patch(String authorization, String path, String body) {
        return mvc.patch().uri("/api/v1" + path).header(HttpHeaders.AUTHORIZATION, authorization)
                .contentType(MediaType.APPLICATION_JSON).content(body).exchange();
    }

    private String bearer(User user) {
        return "Bearer " + tokenService.issue(user).accessToken();
    }

    /** Corpo com a posição a tantos metros ao norte das lojas. */
    private MvcTestResult detail(UUID id) {
        return mvc.get().uri("/api/v1/visits/" + id).header(HttpHeaders.AUTHORIZATION, bearer(supervisor)).exchange();
    }

    private static String location(double metersAway, String extraFields) {
        return "{\"latitude\": " + (LATITUDE + metersAway / METERS_PER_DEGREE) + ", \"longitude\": " + LONGITUDE
                + extraFields + "}";
    }

    private UUID saveVisit(Store visited) {
        return saveVisit(visited, calendar.today());
    }

    private UUID saveVisit(Store visited, LocalDate date) {
        return visitRepository.saveAndFlush(
                Visit.schedule(visited, promoter, supervisor, date, null, List.of("Fotografar"), date, NOW)).getId();
    }

    private Store saveStore(Integer radius) {
        Store created = Store.create("Aurora", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", LATITUDE,
                LONGITUDE, NOW);
        created.changeCheckInRadius(radius);
        return storeRepository.saveAndFlush(created);
    }

    private User saveUser(Role role) {
        return userRepository.saveAndFlush(
                User.create("Pessoa", UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private void assertStatus(UUID id, VisitStatus status) {
        assertThat(visitRepository.findById(id).orElseThrow().getStatus()).isEqualTo(status);
    }

    private static void assertBusinessRule(MvcTestResult result, String detail) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .bodyJson().extractingPath("$.detail").isEqualTo(detail);
    }
}
