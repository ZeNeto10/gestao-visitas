package br.com.zeneto.api.visit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.dto.ScheduleVisitRequest;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.mapper.VisitMapper;
import br.com.zeneto.api.visit.repository.VisitRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class VisitServiceTest {

    private static final UUID STORE_ID = UUID.randomUUID();
    private static final UUID PROMOTER_ID = UUID.randomUUID();
    private static final UUID SUPERVISOR_ID = UUID.randomUUID();
    private static final LocalDate DEC_19 = LocalDate.of(2026, 12, 19);
    private static final Instant ONE_SECOND_BEFORE_MIDNIGHT = Instant.parse("2026-12-20T02:59:59Z");
    private static final Instant MIDNIGHT = Instant.parse("2026-12-20T03:00:00Z");

    @Mock
    private VisitRepository visitRepository;

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private UserRepository userRepository;

    @BeforeEach
    void setUp() {
        Store store = Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", 0, 0, MIDNIGHT);
        lenient().when(storeRepository.findByIdForShare(STORE_ID)).thenReturn(Optional.of(store));
        lenient().when(userRepository.findByIdForShare(PROMOTER_ID)).thenReturn(Optional.of(user(PROMOTER_ID, Role.PROMOTER)));
        lenient().when(userRepository.findById(SUPERVISOR_ID))
                .thenReturn(Optional.of(user(SUPERVISOR_ID, Role.SUPERVISOR)));
        lenient().when(visitRepository.saveAndFlush(any(Visit.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void shouldAcceptTodayUntilLastSecondOfTheDayInSaoPaulo() {
        // Em UTC já é dia 20, mas em São Paulo ainda é dia 19
        assertThat(serviceAt(ONE_SECOND_BEFORE_MIDNIGHT).schedule(request(DEC_19), SUPERVISOR_ID).scheduledDate())
                .isEqualTo(DEC_19);
    }

    @Test
    void shouldRejectPreviousDayRightAfterMidnightInSaoPaulo() {
        assertThatThrownBy(() -> serviceAt(MIDNIGHT).schedule(request(DEC_19), SUPERVISOR_ID))
                .isInstanceOf(BusinessRuleException.class);
        verify(visitRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldMoveOneYearLimitOnlyAtMidnightInSaoPaulo() {
        LocalDate dec20NextYear = LocalDate.of(2027, 12, 20);

        // Em UTC já é dia 20, mas o limite ainda é contado a partir do dia 19
        assertThatThrownBy(() -> serviceAt(ONE_SECOND_BEFORE_MIDNIGHT).schedule(request(dec20NextYear), SUPERVISOR_ID))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(serviceAt(MIDNIGHT).schedule(request(dec20NextYear), SUPERVISOR_ID).scheduledDate())
                .isEqualTo(dec20NextYear);
    }

    @Test
    void shouldRejectWhenBlockingVisitExistsOnSameDay() {
        when(visitRepository.existsByPromoterIdAndStoreIdAndScheduledDateAndStatusIn(eq(PROMOTER_ID), eq(STORE_ID),
                eq(DEC_19), eq(VisitStatus.BLOCKING_NEW_VISIT))).thenReturn(true);

        assertThatThrownBy(() -> serviceAt(ONE_SECOND_BEFORE_MIDNIGHT).schedule(request(DEC_19), SUPERVISOR_ID))
                .isInstanceOfSatisfying(ConflictException.class, ex -> assertThat(ex.getField()).contains("scheduledDate"))
                .hasMessage(VisitService.VISIT_ALREADY_SCHEDULED);
    }

    @Test
    void shouldTranslateOnlyUniqueVisitViolationIntoConflict() {
        VisitService service = serviceAt(ONE_SECOND_BEFORE_MIDNIGHT);
        DataIntegrityViolationException other = violationOf("ck_visits_status");
        when(visitRepository.saveAndFlush(any(Visit.class)))
                .thenThrow(violationOf("uk_visits_promoter_store_date"))
                .thenThrow(other);

        assertThatThrownBy(() -> service.schedule(request(DEC_19), SUPERVISOR_ID))
                .isInstanceOfSatisfying(ConflictException.class, ex -> assertThat(ex.getField()).contains("scheduledDate"))
                .hasMessage(VisitService.VISIT_ALREADY_SCHEDULED);
        assertThatThrownBy(() -> service.schedule(request(DEC_19), SUPERVISOR_ID)).isSameAs(other);
    }

    @Test
    void shouldReturnNotFoundWhenStoreOrPromoterDoesNotExist() {
        VisitService service = serviceAt(MIDNIGHT);

        assertThatThrownBy(() -> service.schedule(
                new ScheduleVisitRequest(UUID.randomUUID(), PROMOTER_ID, DEC_19, null, null), SUPERVISOR_ID))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(VisitService.STORE_NOT_FOUND);
        assertThatThrownBy(() -> service.schedule(
                new ScheduleVisitRequest(STORE_ID, UUID.randomUUID(), DEC_19, null, null), SUPERVISOR_ID))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(VisitService.PROMOTER_NOT_FOUND);
    }

    @Test
    void shouldAllowMissingVisitOnlyAfterMidnightOfScheduledDateInSaoPaulo() {
        UUID id = UUID.randomUUID();
        LocalDate dec20 = DEC_19.plusDays(1);
        Visit visit = Visit.schedule(storeRepository.findByIdForShare(STORE_ID).orElseThrow(),
                user(PROMOTER_ID, Role.PROMOTER), user(SUPERVISOR_ID, Role.SUPERVISOR), dec20, null, List.of(),
                DEC_19, MIDNIGHT);
        when(visitRepository.findWithDetailsById(id)).thenReturn(Optional.of(visit));

        // Em UTC já é dia 20, mas em São Paulo ainda é dia 19
        assertThatThrownBy(() -> serviceAt(ONE_SECOND_BEFORE_MIDNIGHT).miss(id, SUPERVISOR_ID, null))
                .isInstanceOf(BusinessRuleException.class);
        VisitResponse missed = serviceAt(MIDNIGHT).miss(id, SUPERVISOR_ID, null);
        assertThat(missed.status()).isEqualTo(VisitStatus.MISSED);
        assertThat(missed.dismissal()).isEqualTo(new VisitResponse.Dismissal(MIDNIGHT, SUPERVISOR_ID));
    }

    private VisitService serviceAt(Instant now) {
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        return new VisitService(visitRepository, storeRepository, userRepository, new VisitMapper(),
                new OperationCalendar(clock, ZoneId.of("America/Sao_Paulo")), clock);
    }

    private static ScheduleVisitRequest request(LocalDate date) {
        return new ScheduleVisitRequest(STORE_ID, PROMOTER_ID, date, null, List.of("Fotografar"));
    }

    private static User user(UUID id, Role role) {
        User user = User.create("Pessoa", "pessoa@example.com", "{bcrypt}hash", role, MIDNIGHT);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static DataIntegrityViolationException violationOf(String constraint) {
        return new DataIntegrityViolationException("erro",
                new ConstraintViolationException("erro", new SQLException(), constraint));
    }
}
