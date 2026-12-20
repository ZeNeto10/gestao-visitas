package br.com.zeneto.api.visit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import br.com.zeneto.api.config.CheckInProperties;
import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.dto.CheckInRequest;
import br.com.zeneto.api.visit.dto.CheckOutRequest;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.mapper.VisitMapper;
import br.com.zeneto.api.visit.repository.VisitRepository;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class VisitExecutionServiceTest {

    private static final UUID VISIT_ID = UUID.randomUUID();
    private static final UUID ITEM_ID = UUID.randomUUID();
    private static final UUID PROMOTER_ID = UUID.randomUUID();
    private static final LocalDate DEC_20 = LocalDate.of(2026, 12, 20);
    private static final Instant MIDNIGHT = Instant.parse("2026-12-20T03:00:00Z");
    private static final CheckInRequest AT_STORE = new CheckInRequest(-23.5, -46.6, null);

    @Mock
    private VisitRepository visitRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private EntityManager entityManager;

    private final Logger logger = (Logger) LoggerFactory.getLogger(VisitExecutionService.class);
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private User promoter;
    private Visit visit;

    @BeforeEach
    void setUp() {
        promoter = User.create("Diego", "diego@example.com", "{bcrypt}hash", Role.PROMOTER, MIDNIGHT);
        ReflectionTestUtils.setField(promoter, "id", PROMOTER_ID);
        User supervisor = User.create("Bruno", "bruno@example.com", "{bcrypt}hash", Role.SUPERVISOR, MIDNIGHT);
        Store store = Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", -23.5, -46.6,
                MIDNIGHT);
        visit = Visit.schedule(store, promoter, supervisor, DEC_20, null, List.of("Fotografar"), DEC_20, MIDNIGHT);
        ReflectionTestUtils.setField(visit.getChecklist().getFirst(), "id", ITEM_ID);
        lenient().when(userRepository.findByIdForShare(PROMOTER_ID)).thenReturn(Optional.of(promoter));
        lenient().when(visitRepository.findWithDetailsById(VISIT_ID)).thenReturn(Optional.of(visit));
        logs.start();
        logger.addAppender(logs);
    }

    @AfterEach
    void detachAppender() {
        logger.detachAppender(logs);
    }

    @Test
    void shouldAllowCheckInOnlyFromMidnightToLastSecondOfScheduledDateInSaoPaulo() {
        // 23:59:59 do dia 19 em São Paulo, embora em UTC já seja dia 20
        assertRejected(MIDNIGHT.minusSeconds(1), "O check-in só é permitido na data agendada.");
        assertRejected(MIDNIGHT.plusSeconds(86_400), "O check-in só é permitido na data agendada.");

        assertThat(serviceAt(MIDNIGHT.plusSeconds(86_399)).checkIn(VISIT_ID, PROMOTER_ID, AT_STORE).checkIn().at())
                .isEqualTo(MIDNIGHT.plusSeconds(86_399));
    }

    @Test
    void shouldLogCheckInWithUserAndVisitButWithoutCoordinates() {
        serviceAt(MIDNIGHT).checkIn(VISIT_ID, PROMOTER_ID, AT_STORE);

        assertLog(Level.INFO, "Check-in realizado");
        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
    }

    @Test
    void shouldLogReasonWhenCheckInIsRejected() {
        CheckInRequest farAway = new CheckInRequest(-23.6, -46.6, null);

        assertThatThrownBy(() -> serviceAt(MIDNIGHT).checkIn(VISIT_ID, PROMOTER_ID, farAway))
                .isInstanceOf(BusinessRuleException.class);

        assertLog(Level.WARN, "Check-in recusado");
        assertThat(logs.list.getFirst().getKeyValuePairs()).singleElement()
                .satisfies(pair -> assertThat(pair.value).asString().startsWith("Você está a 11120 m da loja."));
    }

    @Test
    void shouldForbidUserWhoIsNoLongerActivePromoter() {
        promoter.deactivate();
        assertForbidden(PROMOTER_ID);

        promoter.activate();
        promoter.changeRole(Role.SUPERVISOR);
        assertForbidden(PROMOTER_ID);

        assertForbidden(UUID.randomUUID());
    }

    @Test
    void shouldHideVisitOfAnotherPromoter() {
        UUID otherId = UUID.randomUUID();
        User other = User.create("Elisa", "elisa@example.com", "{bcrypt}hash", Role.PROMOTER, MIDNIGHT);
        lenient().when(userRepository.findByIdForShare(otherId)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> serviceAt(MIDNIGHT).checkIn(VISIT_ID, otherId, AT_STORE))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage("Visita não encontrada.");
    }

    @Test
    void shouldRejectWhenAnotherVisitIsInProgress() {
        lenient().when(visitRepository.existsByPromoterIdAndStatusAndIdNot(PROMOTER_ID, VisitStatus.IN_PROGRESS,
                VISIT_ID)).thenReturn(true);

        assertRejected(MIDNIGHT, VisitExecutionService.ANOTHER_VISIT_IN_PROGRESS);
    }

    @Test
    void shouldTranslateUniqueViolationOfSimultaneousCheckIn() {
        doThrow(violationOf("uk_visits_promoter_in_progress")).when(visitRepository).flush();

        assertRejected(MIDNIGHT, VisitExecutionService.ANOTHER_VISIT_IN_PROGRESS);
    }

    @Test
    void shouldNotHideOtherDatabaseErrors() {
        DataIntegrityViolationException other = violationOf("ck_visits_status");
        doThrow(other).when(visitRepository).flush();

        assertThatThrownBy(() -> serviceAt(MIDNIGHT).checkIn(VISIT_ID, PROMOTER_ID, AT_STORE)).isSameAs(other);
    }

    @Test
    void shouldIncrementVisitVersionOnlyWhenChecklistItemChanges() {
        VisitExecutionService service = serviceAt(MIDNIGHT);
        service.checkIn(VISIT_ID, PROMOTER_ID, AT_STORE);

        service.markChecklistItem(VISIT_ID, ITEM_ID, PROMOTER_ID, true);
        assertThat(service.markChecklistItem(VISIT_ID, ITEM_ID, PROMOTER_ID, true).checklist())
                .singleElement().satisfies(item -> assertThat(item.done()).isTrue());

        verify(entityManager, times(1)).lock(visit, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    @Test
    void shouldAllowCheckOutAfterMidnightAndLogIt() {
        serviceAt(MIDNIGHT).checkIn(VISIT_ID, PROMOTER_ID, AT_STORE);
        logs.list.clear();
        Instant nextDay = MIDNIGHT.plusSeconds(86_400);

        VisitResponse response = serviceAt(nextDay).checkOut(VISIT_ID, PROMOTER_ID,
                new CheckOutRequest(-23.5, -46.6, 8.0));

        assertThat(response.status()).isEqualTo(VisitStatus.COMPLETED);
        assertThat(response.checkOut()).isEqualTo(new VisitResponse.CheckOut(nextDay, -23.5, -46.6, 8.0));
        assertLog(Level.INFO, "Check-out realizado");
    }

    @Test
    void shouldLogRejectedCheckOut() {
        assertThatThrownBy(() -> serviceAt(MIDNIGHT).checkOut(VISIT_ID, PROMOTER_ID, null))
                .isInstanceOf(BusinessRuleException.class);

        assertLog(Level.WARN, "Check-out recusado");
    }

    private VisitExecutionService serviceAt(Instant now) {
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        return new VisitExecutionService(visitRepository, userRepository, entityManager, new VisitMapper(),
                new OperationCalendar(clock, ZoneId.of("America/Sao_Paulo")), clock, new CheckInProperties(100));
    }

    private void assertRejected(Instant now, String message) {
        assertThatThrownBy(() -> serviceAt(now).checkIn(VISIT_ID, PROMOTER_ID, AT_STORE))
                .isInstanceOf(BusinessRuleException.class).hasMessage(message);
    }

    private void assertForbidden(UUID userId) {
        assertThatThrownBy(() -> serviceAt(MIDNIGHT).checkIn(VISIT_ID, userId, AT_STORE))
                .isInstanceOf(ForbiddenActionException.class)
                .hasMessage(VisitExecutionService.NOT_ACTIVE_PROMOTER);
        assertThatThrownBy(() -> serviceAt(MIDNIGHT).checkOut(VISIT_ID, userId, null))
                .isInstanceOf(ForbiddenActionException.class)
                .hasMessage(VisitExecutionService.NOT_ACTIVE_PROMOTER);
        assertThatThrownBy(() -> serviceAt(MIDNIGHT).markChecklistItem(VISIT_ID, ITEM_ID, userId, true))
                .isInstanceOf(ForbiddenActionException.class)
                .hasMessage(VisitExecutionService.NOT_ACTIVE_PROMOTER);
    }

    private void assertLog(Level level, String message) {
        assertThat(logs.list).singleElement().satisfies(event -> {
            assertThat(event.getLevel()).isEqualTo(level);
            assertThat(event.getFormattedMessage()).isEqualTo(message);
            assertThat(event.getMDCPropertyMap())
                    .containsEntry("userId", PROMOTER_ID.toString()).containsEntry("visitId", VISIT_ID.toString());
            assertThat(event.toString() + event.getKeyValuePairs()).doesNotContain("23.5", "23.6", "46.6");
        });
    }

    private static DataIntegrityViolationException violationOf(String constraint) {
        return new DataIntegrityViolationException("erro",
                new ConstraintViolationException("erro", new SQLException(), constraint));
    }
}
