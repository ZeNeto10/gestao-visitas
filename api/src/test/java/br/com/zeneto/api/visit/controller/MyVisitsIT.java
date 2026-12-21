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
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.dto.VisitSummaryResponse;
import br.com.zeneto.api.visit.mapper.VisitMapper;
import br.com.zeneto.api.visit.repository.VisitRepository;
import br.com.zeneto.api.visit.service.VisitService;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class MyVisitsIT {

    private static final String MY_VISITS = "/api/v1/visits/me/";
    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final Pageable BY_DATE = PageRequest.of(0, 20, Sort.by("scheduledDate"));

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

    private Store store;
    private User supervisor;
    private User diego;
    private User elisa;

    @BeforeEach
    void setUp() {
        cleanUp();
        store = storeRepository.saveAndFlush(Store.create("Aurora", "Rua A, 1", "São Paulo", BrazilianState.SP,
                "Centro", -23.5, -46.6, NOW));
        supervisor = saveUser("Bruno", Role.SUPERVISOR);
        diego = saveUser("Diego", Role.PROMOTER);
        elisa = saveUser("Elisa", Role.PROMOTER);
    }

    @AfterEach
    void cleanUp() {
        visitRepository.deleteAll();
        storeRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
    }

    // ---------------------------------------------------------------- regras de data, com relógio fixo

    @ParameterizedTest
    @CsvSource({
        "2026-12-20T02:59:59Z, 2026-12-19", // 23:59:59 do dia 19 em São Paulo; dia 20 em UTC
        "2026-12-20T03:00:00Z, 2026-12-20"
    })
    void shouldChangeTodayOnlyAtMidnightInSaoPaulo(Instant now, LocalDate expected) {
        saveVisits(diego, "2026-12-18", "2026-12-19", "2026-12-20", "2026-12-21");

        assertThat(dates(serviceAt(now).findToday(diego.getId(), BY_DATE))).containsExactly(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "2026-12-21T02:59:59Z, 2026-12-14, 2026-12-20", // domingo, 23:59:59 em São Paulo
        "2026-12-21T03:00:00Z, 2026-12-21, 2026-12-27"  // segunda-feira, 00:00
    })
    void shouldListWeekFromMondayToSundayInSaoPaulo(Instant now, LocalDate monday, LocalDate sunday) {
        saveVisits(diego, "2026-12-13", "2026-12-14", "2026-12-20", "2026-12-21", "2026-12-27", "2026-12-28");

        assertThat(dates(serviceAt(now).findCurrentWeek(diego.getId(), BY_DATE))).containsExactly(monday, sunday);
    }

    /** O dia do check-in é o de São Paulo, e não o do UTC nem o do navegador. */
    @ParameterizedTest
    @CsvSource({
        "2026-12-20T02:59:59Z, CHECK_IN",
        "2026-12-20T03:00:00Z, ''"
    })
    void shouldAllowCheckInOnlyOnTheScheduledDayInSaoPaulo(Instant now, String expected) {
        saveVisits(diego, "2026-12-19");

        assertThat(serviceAt(now).findCurrentWeek(diego.getId(), BY_DATE).getContent())
                .singleElement().extracting(visit -> visit.allowedActions().stream().map(Enum::name).toList())
                .isEqualTo(expected.isEmpty() ? List.of() : List.of(expected));
    }

    @Test
    void shouldListWeekAcrossYears() {
        saveVisits(diego, "2026-12-27", "2026-12-28", "2027-01-03", "2027-01-04");

        assertThat(dates(serviceAt(Instant.parse("2027-01-01T12:00:00Z")).findCurrentWeek(diego.getId(), BY_DATE)))
                .containsExactly(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3));
    }

    // ---------------------------------------------------------------- endpoints

    @Test
    void shouldListOnlyOwnVisitsOfTodayAndOfTheWeekFromEarliestDate() {
        LocalDate today = calendar.today();
        LocalDate monday = calendar.startOfWeek();
        LocalDate sunday = monday.plusDays(6);
        for (LocalDate date : List.of(sunday, monday)) {
            if (!date.equals(today)) {
                saveVisit(diego, date);
            }
        }
        saveVisit(diego, today);
        saveVisit(diego, monday.minusDays(1));
        saveVisit(diego, sunday.plusDays(1));
        saveVisit(elisa, today);

        assertThat(scheduledDates(get(diego, "today"))).containsExactly(today.toString());
        assertThat(scheduledDates(get(diego, "week"))).containsExactlyElementsOf(
                List.of(monday, today, sunday).stream().distinct().map(LocalDate::toString).toList());
        assertThat(get(diego, "today?promoterId=" + elisa.getId())).bodyJson()
                .extractingPath("$.content[*].promoter.name").asArray().containsExactly("Diego");
        assertThat(get(diego, "week?size=1")).bodyJson().extractingPath("$.content.length()").isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"today", "week"})
    void shouldReturnEmptyPageWhenPromoterHasNoVisits(String period) {
        assertThat(scheduledDates(get(diego, period))).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "SUPERVISOR"})
    void shouldAllowOnlyPromoter(Role role) {
        User user = saveUser("Outra pessoa", role);

        assertThat(get(user, "today")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get(user, "week")).hasStatus(HttpStatus.FORBIDDEN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"today", "week"})
    void shouldRequireTokenAndRejectInvalidSort(String period) {
        assertThat(mvc.get().uri(MY_VISITS + period)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get(diego, period + "?sort=version")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("sort");
    }

    private VisitService serviceAt(Instant now) {
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        return new VisitService(visitRepository, storeRepository, userRepository, new VisitMapper(),
                new OperationCalendar(clock, ZoneId.of("America/Sao_Paulo")), clock);
    }

    private void saveVisits(User promoter, String... dates) {
        for (String date : dates) {
            saveVisit(promoter, LocalDate.parse(date));
        }
    }

    private void saveVisit(User promoter, LocalDate date) {
        visitRepository.saveAndFlush(
                Visit.schedule(store, promoter, supervisor, date, null, List.of("Fotografar"), date, NOW));
    }

    private User saveUser(String name, Role role) {
        return userRepository.saveAndFlush(
                User.create(name, UUID.randomUUID() + "@example.com", "{bcrypt}hash", role, NOW));
    }

    private MvcTestResult get(User actor, String path) {
        return mvc.get().uri(MY_VISITS + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenService.issue(actor).accessToken()).exchange();
    }

    private static List<LocalDate> dates(Page<VisitSummaryResponse> page) {
        return page.map(VisitSummaryResponse::scheduledDate).getContent();
    }

    private static List<String> scheduledDates(MvcTestResult result) {
        assertThat(result).hasStatusOk();
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                "$.content[*].scheduledDate");
    }
}
