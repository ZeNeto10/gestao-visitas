package br.com.zeneto.api.visit.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class VisitStatusTest {

    @ParameterizedTest
    @CsvSource({
        "SCHEDULED,   IN_PROGRESS MISSED CANCELED",
        "IN_PROGRESS, COMPLETED",
        "COMPLETED,   ''",
        "MISSED,      ''",
        "CANCELED,    ''"
    })
    void shouldAllowOnlyTransitionsOfTheStateMachine(VisitStatus current, String allowed) {
        assertThat(Arrays.stream(VisitStatus.values()).filter(current::canChangeTo).map(Enum::name))
                .containsExactly(allowed.isEmpty() ? new String[0] : allowed.split(" "));
    }
}
