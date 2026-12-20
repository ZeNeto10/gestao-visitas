package br.com.zeneto.api.shared.time;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import org.springframework.stereotype.Component;

/**
 * Datas no fuso da operação ({@code app.time.zone-id}). Toda regra de "dia" deve partir daqui: o relógio da
 * aplicação é UTC, que às 21h de São Paulo já está no dia seguinte.
 */
@Component
public class OperationCalendar {

    private final Clock clock;

    public OperationCalendar(Clock clock, ZoneId operationZoneId) {
        this.clock = clock.withZone(operationZoneId);
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Segunda-feira da semana atual; a semana vai de segunda a domingo. */
    public LocalDate startOfWeek() {
        return today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }
}
