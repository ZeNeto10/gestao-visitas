package br.com.zeneto.api.visit.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.CheckInLocation;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.repository.VisitRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Ações permitidas nas respostas de visita, conforme quem consulta e a data de hoje no fuso da operação. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class AllowedActionsIT {

    private static final String VISITS = "/api/v1/visits";
    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");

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

    private Store aurora;
    private User supervisor;
    private User diego;
    private User elisa;
    private Visit started;

    /** As observações identificam cada visita: todas são do Diego, menos a da Elisa. */
    @BeforeEach
    void setUp() {
        cleanUp();
        aurora = saveStore("Aurora");
        Store boreal = saveStore("Boreal");
        supervisor = saveUser("Bruno", Role.SUPERVISOR);
        diego = saveUser("Diego", Role.PROMOTER);
        elisa = saveUser("Elisa", Role.PROMOTER);
        LocalDate today = calendar.today();
        saveVisit("ontem", aurora, diego, today.minusDays(1));
        saveVisit("hoje", aurora, diego, today);
        saveVisit("amanhã", aurora, diego, today.plusDays(1));
        Visit visit = visit("em andamento", boreal, diego, today);
        visit.checkIn(new CheckInLocation(-23.5, -46.6, null), 100, today, NOW);
        started = visitRepository.saveAndFlush(visit);
        saveVisit("da Elisa", boreal, elisa, today);
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldListSupervisorActionsByDateAndSituation() {
        assertThat(actionsByNotes(get(supervisor, "?sort=createdAt"))).isEqualTo(Map.of(
                "ontem", List.of("CANCEL", "MISS"),
                "hoje", List.of("CANCEL", "MISS"),
                "amanhã", List.of("CANCEL"),
                "em andamento", List.of("CLOSE"),
                "da Elisa", List.of("CANCEL", "MISS")));
    }

    @Test
    void shouldListNoActionsToAdmin() {
        assertThat(actionsByNotes(get(saveUser("Alice", Role.ADMIN), "?sort=createdAt")).values())
                .hasSize(5).allSatisfy(actions -> assertThat(actions).isEmpty());
    }

    @Test
    void shouldListOnlyCheckInOfTodayAndActionsOfTheVisitInProgressToPromoter() {
        assertThat(actionsByNotes(get(diego, "?sort=createdAt"))).isEqualTo(Map.of(
                "ontem", List.of(),
                "hoje", List.of("CHECK_IN"),
                "amanhã", List.of(),
                "em andamento", List.of("UPDATE_CHECKLIST", "CHECK_OUT")));
        assertThat(actionsByNotes(get(diego, "/me/today?sort=createdAt"))).isEqualTo(Map.of(
                "hoje", List.of("CHECK_IN"),
                "em andamento", List.of("UPDATE_CHECKLIST", "CHECK_OUT")));
    }

    @Test
    void shouldShowActionsOfWhoSeesTheVisitDetail() {
        assertThat(get(supervisor, "/" + started.getId())).bodyJson().extractingPath("$.allowedActions")
                .asArray().containsExactly("CLOSE");
        assertThat(get(diego, "/" + started.getId())).bodyJson().extractingPath("$.allowedActions")
                .asArray().containsExactly("UPDATE_CHECKLIST", "CHECK_OUT");
    }

    @Test
    void shouldReturnActionsLeftAfterEachAction() {
        String elisaVisit = visitRepository.findAll().stream()
                .filter(visit -> "da Elisa".equals(visit.getNotes())).findFirst().orElseThrow().getId().toString();

        MvcTestResult checkIn = mvc.patch().uri(VISITS + "/" + elisaVisit + "/check-in")
                .header(HttpHeaders.AUTHORIZATION, bearer(elisa)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"latitude\":-23.5,\"longitude\":-46.6}").exchange();
        MvcTestResult close = mvc.patch().uri(VISITS + "/" + elisaVisit + "/close")
                .header(HttpHeaders.AUTHORIZATION, bearer(supervisor)).exchange();

        assertThat(checkIn).hasStatusOk().bodyJson().extractingPath("$.allowedActions").asArray()
                .containsExactly("UPDATE_CHECKLIST", "CHECK_OUT");
        assertThat(close).hasStatusOk().bodyJson().extractingPath("$.allowedActions").asArray().isEmpty();
    }

    private void saveVisit(String notes, Store store, User promoter, LocalDate date) {
        visitRepository.saveAndFlush(visit(notes, store, promoter, date));
    }

    private Visit visit(String notes, Store store, User promoter, LocalDate date) {
        return Visit.schedule(store, promoter, supervisor, date, notes, List.of("Fotografar"), date, NOW);
    }

    private Store saveStore(String name) {
        return storeRepository.saveAndFlush(Store.create(name, "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro",
                -23.5, -46.6, NOW));
    }

    private User saveUser(String name, Role role) {
        return userRepository.saveAndFlush(
                User.create(name, UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private MvcTestResult get(User actor, String path) {
        return mvc.get().uri(VISITS + path).header(HttpHeaders.AUTHORIZATION, bearer(actor)).exchange();
    }

    private String bearer(User actor) {
        return "Bearer " + tokenService.issue(actor).accessToken();
    }

    /** Na ordem da página. */
    private static Map<String, List<String>> actionsByNotes(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        String body = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
        List<String> notes = JsonPath.read(body, "$.content[*].notes");
        Map<String, List<String>> actions = new LinkedHashMap<>();
        for (int index = 0; index < notes.size(); index++) {
            actions.put(notes.get(index), JsonPath.read(body, "$.content[" + index + "].allowedActions"));
        }
        return actions;
    }
}
