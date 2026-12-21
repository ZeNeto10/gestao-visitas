package br.com.zeneto.api.visit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.offset;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class VisitTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final UUID AUTHOR_ID = UUID.randomUUID();
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);
    private static final CheckInLocation AT_STORE = new CheckInLocation(-23.5, -46.6, null);

    private final Store store =
            Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", -23.5, -46.6, NOW);
    private final User promoter = user(Role.PROMOTER);
    private final User supervisor = user(Role.SUPERVISOR);

    @Test
    void shouldScheduleVisitWithOrderedPendingChecklist() {
        Visit visit = schedule(promoter, TODAY.plusDays(1), List.of(" Fotografar ", "Repor"));

        assertThat(visit).extracting(Visit::getId, Visit::getStore, Visit::getPromoter, Visit::getSupervisor,
                        Visit::getScheduledDate, Visit::getStatus, Visit::getNotes, Visit::getCreatedAt)
                .containsExactly(null, store, promoter, supervisor, TODAY.plusDays(1), VisitStatus.SCHEDULED,
                        "Observação", NOW);
        assertThat(visit.getChecklist()).extracting(ChecklistItem::getDescription)
                .containsExactly("Fotografar", "Repor");
        assertThat(visit.getChecklist()).allSatisfy(item -> {
            assertThat(item.getId()).isNull();
            assertThat(item.isDone()).isFalse();
        });
    }

    @Test
    void shouldAllowSchedulingForTodayWithEmptyChecklist() {
        assertThat(schedule(promoter, TODAY, List.of()).getChecklist()).isEmpty();
    }

    @Test
    void shouldRejectSchedulingInThePast() {
        assertRejected(promoter, TODAY.minusDays(1), Visit.DATE_IN_THE_PAST);
    }

    @Test
    void shouldLimitSchedulingToOneYearInAdvance() {
        assertThat(schedule(promoter, TODAY.plusYears(1), List.of()).getScheduledDate())
                .isEqualTo(LocalDate.of(2027, 12, 19));
        assertRejected(promoter, TODAY.plusYears(1).plusDays(1), Visit.DATE_TOO_FAR);
        assertRejected(promoter, LocalDate.MAX, Visit.DATE_TOO_FAR);
    }

    @Test
    void shouldRejectInactiveStore() {
        store.deactivate();

        assertRejected(promoter, TODAY, Visit.STORE_INACTIVE);
    }

    @Test
    void shouldRejectInactivePromoter() {
        promoter.deactivate();

        assertRejected(promoter, TODAY, Visit.INVALID_PROMOTER);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = "PROMOTER", mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectUserWhoIsNotPromoter(Role role) {
        assertRejected(user(role), TODAY, Visit.INVALID_PROMOTER);
    }

    @Test
    void shouldStartVisitOnCheckInKeepingLocationAndAccuracy() {
        Visit visit = schedule(promoter, TODAY, List.of());

        visit.checkIn(new CheckInLocation(-23.5, -46.6, 12.5), 100, TODAY, NOW);

        assertThat(visit).extracting(Visit::getStatus, Visit::getCheckInAt, Visit::getCheckInLatitude,
                        Visit::getCheckInLongitude, Visit::getCheckInAccuracyMeters)
                .containsExactly(VisitStatus.IN_PROGRESS, NOW, -23.5, -46.6, 12.5);
    }

    @Test
    void shouldKeepDistanceAndRadiusApplied() {
        store.changeCheckInRadius(300);
        Visit visit = schedule(promoter, TODAY, List.of());
        assertThat(visit.getCheckInDistanceMeters()).isNull();
        assertThat(visit.getCheckInRadiusMeters()).isNull();

        visit.checkIn(new CheckInLocation(-23.5 + 250.2 / 111_194.93, -46.6, null), 100, TODAY, NOW);

        assertThat(visit.getCheckInDistanceMeters()).isCloseTo(250.2, offset(0.01));
        assertThat(visit.getCheckInRadiusMeters()).isEqualTo(300);
    }

    /** Metros ao norte da loja; um grau de latitude mede 111.194,93 m. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "-,   50,   true", "-,   99.9, true", "-, 100.2, false", "-, 500, false",
        "300, 299,  true", "300, 301,  false",
        "50,  49,   true", "50,  60,   false"
    })
    void shouldUseStoreRadiusOrDefault(Integer storeRadius, double meters, boolean accepted) {
        store.changeCheckInRadius(storeRadius);
        Visit visit = schedule(promoter, TODAY, List.of());
        // Precisão ruim não muda a regra, nem para aceitar nem para recusar
        CheckInLocation location = new CheckInLocation(-23.5 + meters / 111_194.93, -46.6, 5000.0);

        if (accepted) {
            visit.checkIn(location, 100, TODAY, NOW);
            assertThat(visit.getStatus()).isEqualTo(VisitStatus.IN_PROGRESS);
        } else {
            assertThatThrownBy(() -> visit.checkIn(location, 100, TODAY, NOW))
                    .isInstanceOf(BusinessRuleException.class)
                    .hasMessage("Você está a %d m da loja. O check-in só é permitido a até %d m de distância."
                            .formatted((long) Math.ceil(meters), storeRadius == null ? 100 : storeRadius));
            assertThat(visit.getStatus()).isEqualTo(VisitStatus.SCHEDULED);
            assertThat(visit.getCheckInAt()).isNull();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 1})
    void shouldRejectCheckInOnAnotherDate(int days) {
        Visit visit = schedule(promoter, TODAY.plusDays(5), List.of());

        assertThatThrownBy(() -> visit.checkIn(AT_STORE, 100, TODAY.plusDays(5 + days), NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CHECK_IN_ON_ANOTHER_DATE);
    }

    @Test
    void shouldMarkAndUnmarkOnlyTheGivenItemReportingChanges() {
        Visit visit = visitInProgressWithTwoItems();
        UUID second = visit.getChecklist().get(1).getId();

        assertThat(visit.markItem(second, true)).isTrue();
        assertThat(visit.markItem(second, true)).isFalse();
        assertThat(visit.getChecklist()).extracting(ChecklistItem::isDone).containsExactly(false, true);

        assertThat(visit.markItem(second, false)).isTrue();
        assertThat(visit.getChecklist()).extracting(ChecklistItem::isDone).containsExactly(false, false);
    }

    @Test
    void shouldRejectUnknownChecklistItem() {
        Visit visit = visitInProgressWithTwoItems();
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> visit.markItem(unknown, true))
                .isInstanceOf(ResourceNotFoundException.class).hasMessage(Visit.ITEM_NOT_FOUND);
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectChangingChecklistWhenVisitIsNotInProgress(VisitStatus status) {
        Visit visit = visitInProgressWithTwoItems();
        ReflectionTestUtils.setField(visit, "status", status);
        UUID item = visit.getChecklist().getFirst().getId();

        assertThatThrownBy(() -> visit.markItem(item, true))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CHECKLIST_LOCKED);
        assertThat(visit.getChecklist()).extracting(ChecklistItem::isDone).containsOnly(false);
    }

    @Test
    void shouldCompleteVisitCountingPendingItems() {
        Visit visit = visitInProgressWithTwoItems();
        visit.markItem(visit.getChecklist().getFirst().getId(), true);
        assertThat(visit.isCompletedWithPendingItems()).isNull();

        visit.checkOut(new CheckOutLocation(10.0, 20.0, 30.0), NOW.plusSeconds(60));

        assertThat(visit).extracting(Visit::getStatus, Visit::getCheckOutAt, Visit::getCheckOutLatitude,
                        Visit::getCheckOutLongitude, Visit::getCheckOutAccuracyMeters, Visit::getPendingItemsCount,
                        Visit::isCompletedWithPendingItems)
                .containsExactly(VisitStatus.COMPLETED, NOW.plusSeconds(60), 10.0, 20.0, 30.0, 1, true);
    }

    @Test
    void shouldCompleteVisitWithoutPendingItemsNorLocation() {
        Visit allDone = visitInProgressWithTwoItems();
        allDone.getChecklist().forEach(item -> allDone.markItem(item.getId(), true));
        Visit withoutChecklist = schedule(promoter, TODAY, List.of());
        withoutChecklist.checkIn(AT_STORE, 100, TODAY, NOW);

        for (Visit visit : List.of(allDone, withoutChecklist)) {
            visit.checkOut(CheckOutLocation.UNKNOWN, NOW);

            assertThat(visit).extracting(Visit::getCheckOutLatitude, Visit::getPendingItemsCount,
                    Visit::isCompletedWithPendingItems).containsExactly(null, 0, false);
        }
    }

    @Test
    void shouldCloseBySupervisorKeepingCheckOutEmpty() {
        Visit visit = visitInProgressWithTwoItems();
        User closingSupervisor = user(Role.SUPERVISOR);

        visit.closeBySupervisor(closingSupervisor, " Check-out esquecido ", NOW.plusSeconds(60));

        assertThat(visit).extracting(Visit::getStatus, Visit::isClosedBySupervisor, Visit::getClosedAt,
                        Visit::getClosedBy, Visit::getStatusReason, Visit::getCheckOutAt, Visit::getPendingItemsCount)
                .containsExactly(VisitStatus.COMPLETED, true, NOW.plusSeconds(60), closingSupervisor,
                        "Check-out esquecido", null, 2);
    }

    @Test
    void shouldNotMarkAsClosedBySupervisorWhenPromoterChecksOut() {
        Visit visit = visitInProgressWithTwoItems();

        visit.checkOut(CheckOutLocation.UNKNOWN, NOW);

        assertThat(visit.isClosedBySupervisor()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "IN_PROGRESS", mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectCheckOutOrClosureWhenVisitIsNotInProgress(VisitStatus status) {
        Visit visit = schedule(promoter, TODAY, List.of());
        ReflectionTestUtils.setField(visit, "status", status);

        assertThatThrownBy(() -> visit.checkOut(CheckOutLocation.UNKNOWN, NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CANNOT_CHECK_OUT);
        assertThatThrownBy(() -> visit.closeBySupervisor(supervisor, null, NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CANNOT_CLOSE);
        assertThat(visit.getCheckOutAt()).isNull();
        assertThat(visit.getClosedAt()).isNull();
    }

    @Test
    void shouldCancelScheduledVisitKeepingReason() {
        Visit visit = schedule(promoter, TODAY.plusDays(5), List.of());

        visit.cancel(" Loja em reforma ", AUTHOR_ID, NOW);

        assertThat(visit.getStatus()).isEqualTo(VisitStatus.CANCELED);
        assertThat(visit.getStatusReason()).isEqualTo("Loja em reforma");
        assertThat(visit).extracting(Visit::getDismissedAt, Visit::getDismissedById).containsExactly(NOW, AUTHOR_ID);
    }

    @Test
    void shouldCancelAutomaticallyWithoutAuthor() {
        Visit visit = schedule(promoter, TODAY.plusDays(5), List.of());

        visit.cancelAutomatically("Loja desativada", NOW);

        assertThat(visit).extracting(Visit::getStatus, Visit::getStatusReason, Visit::getDismissedAt,
                Visit::getDismissedById).containsExactly(VisitStatus.CANCELED, "Loja desativada", NOW, null);
    }

    @Test
    void shouldMissVisitFromScheduledDateOnWithOptionalReason() {
        Visit today = schedule(promoter, TODAY, List.of());
        Visit past = schedule(promoter, TODAY, List.of());

        today.miss(null, AUTHOR_ID, TODAY, NOW);
        past.miss(" Promotor ausente ", AUTHOR_ID, TODAY.plusDays(10), NOW);

        assertThat(List.of(today, past)).extracting(Visit::getStatus).containsOnly(VisitStatus.MISSED);
        assertThat(List.of(today, past)).extracting(Visit::getStatusReason)
                .containsExactly(null, "Promotor ausente");
        assertThat(List.of(today, past)).allSatisfy(visit -> assertThat(visit)
                .extracting(Visit::getDismissedAt, Visit::getDismissedById).containsExactly(NOW, AUTHOR_ID));
    }

    @Test
    void shouldRejectMissingVisitBeforeScheduledDate() {
        Visit visit = schedule(promoter, TODAY.plusDays(1), List.of());

        assertThatThrownBy(() -> visit.miss(null, AUTHOR_ID, TODAY, NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.MISSED_TOO_EARLY);
        assertThat(visit.getStatus()).isEqualTo(VisitStatus.SCHEDULED);
    }

    @ParameterizedTest
    @EnumSource(value = VisitStatus.class, names = "SCHEDULED", mode = EnumSource.Mode.EXCLUDE)
    void shouldRejectCheckInCancelOrMissWhenVisitWasAlreadyStartedOrClosed(VisitStatus status) {
        Visit visit = schedule(promoter, TODAY.plusDays(1), List.of());
        ReflectionTestUtils.setField(visit, "status", status);

        assertThatThrownBy(() -> visit.checkIn(AT_STORE, 100, TODAY.plusDays(1), NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CANNOT_CHECK_IN);
        assertThatThrownBy(() -> visit.cancel("Motivo", AUTHOR_ID, NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CANNOT_CANCEL);
        assertThatThrownBy(() -> visit.miss("Motivo", AUTHOR_ID, TODAY, NOW))
                .isInstanceOf(BusinessRuleException.class).hasMessage(Visit.CANNOT_MISS);
        assertThat(visit.getStatus()).isEqualTo(status);
        assertThat(visit.getStatusReason()).isNull();
        assertThat(visit.getDismissedAt()).isNull();
    }

    @Test
    void shouldBelongOnlyToItsPromoter() {
        UUID promoterId = UUID.randomUUID();
        ReflectionTestUtils.setField(promoter, "id", promoterId);
        Visit visit = schedule(promoter, TODAY, List.of());

        assertThat(visit.belongsTo(promoterId)).isTrue();
        assertThat(visit.belongsTo(UUID.randomUUID())).isFalse();
    }

    private Visit visitInProgressWithTwoItems() {
        Visit visit = schedule(promoter, TODAY, List.of("Fotografar", "Repor"));
        visit.checkIn(AT_STORE, 100, TODAY, NOW);
        visit.getChecklist().forEach(item -> ReflectionTestUtils.setField(item, "id", UUID.randomUUID()));
        return visit;
    }

    private void assertRejected(User visitor, LocalDate date, String message) {
        assertThatThrownBy(() -> schedule(visitor, date, List.of()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage(message);
    }

    private Visit schedule(User visitor, LocalDate date, List<String> checklist) {
        return Visit.schedule(store, visitor, supervisor, date, "Observação", checklist, TODAY, NOW);
    }

    private static User user(Role role) {
        return User.create("Pessoa", "pessoa@example.com", "{bcrypt}hash", role, NOW);
    }
}
