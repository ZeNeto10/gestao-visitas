package br.com.zeneto.api.visit.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

class VisitAllowedActionsTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");
    /** Data agendada de todas as visitas. */
    private static final LocalDate DAY = LocalDate.of(2026, 12, 19);
    private static final CheckInLocation AT_STORE = new CheckInLocation(-23.5, -46.6, null);
    private static final UUID PROMOTER_ID = UUID.randomUUID();

    private final Store store =
            Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", -23.5, -46.6, NOW);
    private final User promoter = user(Role.PROMOTER, PROMOTER_ID);
    private final User supervisor = user(Role.SUPERVISOR, UUID.randomUUID());

    /** {@code daysAfter}: quantos dias depois da data agendada é hoje. */
    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "SCHEDULED,   0, CHECK_IN",
        "SCHEDULED,  -1, -",
        "SCHEDULED,   1, -",
        "IN_PROGRESS, 0, UPDATE_CHECKLIST CHECK_OUT",
        "IN_PROGRESS, 1, UPDATE_CHECKLIST CHECK_OUT",
        "COMPLETED,   0, -",
        "CANCELED,    0, -",
        "MISSED,      0, -"
    })
    void shouldAllowPromoterOnlyTheActionsOfTheSituationAndDate(VisitStatus status, int daysAfter, String expected) {
        assertThat(visitIn(status).allowedActionsFor(Viewer.promoter(PROMOTER_ID), DAY.plusDays(daysAfter)))
                .isEqualTo(actions(expected));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "-", value = {
        "SCHEDULED,   0, CANCEL MISS",
        "SCHEDULED,  -1, CANCEL",
        "SCHEDULED,   1, CANCEL MISS",
        "IN_PROGRESS, 0, CLOSE",
        "IN_PROGRESS, 1, CLOSE",
        "COMPLETED,   0, -",
        "CANCELED,    0, -",
        "MISSED,      0, -"
    })
    void shouldAllowSupervisorOnlyTheActionsOfTheSituationAndDate(VisitStatus status, int daysAfter, String expected) {
        assertThat(visitIn(status).allowedActionsFor(Viewer.supervisor(UUID.randomUUID()), DAY.plusDays(daysAfter)))
                .isEqualTo(actions(expected));
    }

    @ParameterizedTest
    @EnumSource(VisitStatus.class)
    void shouldAllowNothingToAdminOrToAnotherPromoter(VisitStatus status) {
        Visit visit = visitIn(status);

        assertThat(visit.allowedActionsFor(new Viewer(UUID.randomUUID(), Role.ADMIN), DAY)).isEmpty();
        assertThat(visit.allowedActionsFor(Viewer.promoter(UUID.randomUUID()), DAY)).isEmpty();
    }

    /** As ações permitidas e as próprias ações seguem as mesmas regras. */
    @Test
    void shouldAllowExactlyTheActionsThatSucceed() {
        for (VisitStatus status : VisitStatus.values()) {
            for (int daysAfter = -1; daysAfter <= 1; daysAfter++) {
                LocalDate today = DAY.plusDays(daysAfter);
                List<VisitAction> allowed = new ArrayList<>(
                        visitIn(status).allowedActionsFor(Viewer.promoter(PROMOTER_ID), today));
                allowed.addAll(visitIn(status).allowedActionsFor(Viewer.supervisor(UUID.randomUUID()), today));

                for (VisitAction action : VisitAction.values()) {
                    assertThat(allowed.contains(action))
                            .as("%s em uma visita %s, %d dia(s) depois da data", action, status, daysAfter)
                            .isEqualTo(succeeds(visitIn(status), action, today));
                }
            }
        }
    }

    @Test
    void shouldTellEachActionItsOnlyRole() {
        assertThat(Arrays.stream(VisitAction.values()).map(VisitAction::performedBy)).containsExactly(
                Role.PROMOTER, Role.PROMOTER, Role.PROMOTER, Role.SUPERVISOR, Role.SUPERVISOR, Role.SUPERVISOR);
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, true", "SUPERVISOR, true", "PROMOTER, false"})
    void shouldLetOnlyAdminAndSupervisorViewAllVisits(Role role, boolean canViewAll) {
        assertThat(new Viewer(UUID.randomUUID(), role).canViewAll()).isEqualTo(canViewAll);
    }

    private static boolean succeeds(Visit visit, VisitAction action, LocalDate today) {
        try {
            switch (action) {
                case CHECK_IN -> visit.checkIn(AT_STORE, 100, today, NOW);
                case UPDATE_CHECKLIST -> visit.markItem(visit.getChecklist().getFirst().getId(), true);
                case CHECK_OUT -> visit.checkOut(CheckOutLocation.UNKNOWN, NOW);
                case CANCEL -> visit.cancel("Motivo", UUID.randomUUID(), NOW);
                case MISS -> visit.miss("Motivo", UUID.randomUUID(), today, NOW);
                case CLOSE -> visit.closeBySupervisor(user(Role.SUPERVISOR, UUID.randomUUID()), null, NOW);
            }
            return true;
        } catch (BusinessRuleException ex) {
            return false;
        }
    }

    private Visit visitIn(VisitStatus status) {
        Visit visit = Visit.schedule(store, promoter, supervisor, DAY, null, List.of("Fotografar"), DAY, NOW);
        visit.getChecklist().forEach(item -> ReflectionTestUtils.setField(item, "id", UUID.randomUUID()));
        switch (status) {
            case SCHEDULED -> { }
            case IN_PROGRESS -> visit.checkIn(AT_STORE, 100, DAY, NOW);
            case COMPLETED -> {
                visit.checkIn(AT_STORE, 100, DAY, NOW);
                visit.checkOut(CheckOutLocation.UNKNOWN, NOW);
            }
            case CANCELED -> visit.cancel("Motivo", UUID.randomUUID(), NOW);
            case MISSED -> visit.miss("Motivo", UUID.randomUUID(), DAY, NOW);
        }
        assertThat(visit.getStatus()).isEqualTo(status);
        return visit;
    }

    private static List<VisitAction> actions(String names) {
        return names == null ? List.of() : Arrays.stream(names.split(" ")).map(VisitAction::valueOf).toList();
    }

    private static User user(Role role, UUID id) {
        User user = User.create("Pessoa", "pessoa@example.com", "{bcrypt}hash", role, NOW);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
