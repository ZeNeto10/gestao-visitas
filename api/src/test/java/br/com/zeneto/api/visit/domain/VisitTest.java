package br.com.zeneto.api.visit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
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
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class VisitTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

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
    void shouldBelongOnlyToItsPromoter() {
        UUID promoterId = UUID.randomUUID();
        ReflectionTestUtils.setField(promoter, "id", promoterId);
        Visit visit = schedule(promoter, TODAY, List.of());

        assertThat(visit.belongsTo(promoterId)).isTrue();
        assertThat(visit.belongsTo(UUID.randomUUID())).isFalse();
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
