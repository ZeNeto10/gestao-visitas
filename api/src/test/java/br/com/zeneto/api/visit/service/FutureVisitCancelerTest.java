package br.com.zeneto.api.visit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.repository.VisitRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FutureVisitCancelerTest {

    private final VisitRepository visitRepository = mock(VisitRepository.class);

    @ParameterizedTest
    @CsvSource({
        "2026-12-20T02:59:59Z, 2026-12-19", // 23:59:59 do dia 19 em São Paulo: as visitas do dia 19 ainda contam
        "2026-12-20T03:00:00Z, 2026-12-20"
    })
    void shouldCountFutureFromTodayInSaoPaulo(Instant now, LocalDate today) {
        UUID id = UUID.randomUUID();
        when(visitRepository.findByStoreIdAndStatusAndScheduledDateGreaterThanEqualOrderById(
                id, VisitStatus.SCHEDULED, today)).thenReturn(List.of(mock(Visit.class), mock(Visit.class)));
        when(visitRepository.findByPromoterIdAndStatusAndScheduledDateGreaterThanEqualOrderById(
                id, VisitStatus.SCHEDULED, today)).thenReturn(List.of(mock(Visit.class)));
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);
        FutureVisitCanceler canceler = new FutureVisitCanceler(visitRepository,
                new OperationCalendar(clock, ZoneId.of("America/Sao_Paulo")), clock);

        assertThat(canceler.cancelFutureVisitsOfStore(id)).isEqualTo(2);
        assertThat(canceler.cancelFutureVisitsOfPromoter(id)).isEqualTo(1);
    }
}
