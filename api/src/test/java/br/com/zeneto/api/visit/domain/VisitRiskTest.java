package br.com.zeneto.api.visit.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class VisitRiskTest {

    @ParameterizedTest
    @CsvSource({"LOW, 0", "MEDIUM, 0.5", "HIGH, 1"})
    void shouldAcceptKnownRiskWithProbabilityFromZeroToOne(RiskLevel level, double probability) {
        VisitRisk risk = new VisitRisk(level, probability);

        assertThat(risk.level()).isEqualTo(level);
        assertThat(risk.noShowProbability()).isEqualTo(probability);
    }

    @Test
    void shouldHaveNoProbabilityWhenRiskIsUnknown() {
        assertThat(VisitRisk.UNKNOWN).isEqualTo(new VisitRisk(RiskLevel.UNKNOWN, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new VisitRisk(RiskLevel.UNKNOWN, 0.5));
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.01, 1.01, Double.NaN, Double.POSITIVE_INFINITY})
    void shouldRejectProbabilityOutsideZeroToOne(double probability) {
        assertThatIllegalArgumentException().isThrownBy(() -> new VisitRisk(RiskLevel.HIGH, probability));
    }

    @Test
    void shouldRejectIncompleteRisk() {
        assertThatIllegalArgumentException().isThrownBy(() -> new VisitRisk(null, null));
        assertThatIllegalArgumentException().isThrownBy(() -> new VisitRisk(RiskLevel.LOW, null));
    }
}
