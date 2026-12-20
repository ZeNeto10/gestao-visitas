package br.com.zeneto.api.shared.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OperationCalendarTest {

    @ParameterizedTest
    @CsvSource({
        "2026-12-20T00:00:00Z, 2026-12-19", // 21h em São Paulo: UTC já virou o dia
        "2026-12-20T02:59:59Z, 2026-12-19", // 23:59:59 em São Paulo
        "2026-12-20T03:00:00Z, 2026-12-20", // meia-noite em São Paulo
        "2027-01-01T02:59:59Z, 2026-12-31"  // virada de ano
    })
    void shouldUseOperationZoneInsteadOfUtcAroundMidnight(Instant now, LocalDate expected) {
        OperationCalendar calendar =
                new OperationCalendar(Clock.fixed(now, ZoneOffset.UTC), ZoneId.of("America/Sao_Paulo"));

        assertThat(calendar.today()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
        "2026-12-21T02:59:59Z, 2026-12-14", // ainda domingo em São Paulo, segunda em UTC
        "2026-12-21T03:00:00Z, 2026-12-21", // segunda-feira em São Paulo
        "2027-01-01T12:00:00Z, 2026-12-28"  // semana que atravessa o ano
    })
    void shouldStartWeekOnMondayInOperationZone(Instant now, LocalDate expected) {
        OperationCalendar calendar =
                new OperationCalendar(Clock.fixed(now, ZoneOffset.UTC), ZoneId.of("America/Sao_Paulo"));

        assertThat(calendar.startOfWeek()).isEqualTo(expected);
    }
}
