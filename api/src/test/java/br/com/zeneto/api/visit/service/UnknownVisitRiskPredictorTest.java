package br.com.zeneto.api.visit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitRisk;
import br.com.zeneto.api.visit.domain.VisitRiskPredictor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UnknownVisitRiskPredictorTest {

    private final VisitRiskPredictor predictor = new UnknownVisitRiskPredictor();

    @Test
    void shouldAnswerUnknownRiskForEveryVisit() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        Visit first = visit(firstId);
        Visit second = visit(secondId);

        assertThat(predictor.predict(List.of(first, second, first)))
                .containsExactlyInAnyOrderEntriesOf(Map.of(firstId, VisitRisk.UNKNOWN, secondId, VisitRisk.UNKNOWN));
    }

    @Test
    void shouldAnswerNothingWhenThereAreNoVisits() {
        assertThat(predictor.predict(List.of())).isEmpty();
    }

    private static Visit visit(UUID id) {
        Visit visit = mock(Visit.class);
        when(visit.getId()).thenReturn(id);
        return visit;
    }
}
