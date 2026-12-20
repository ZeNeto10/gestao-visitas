package br.com.zeneto.api.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FourDigitYearValidatorTest {

    private final FourDigitYearValidator validator = new FourDigitYearValidator();

    @ParameterizedTest
    @CsvSource({
        "0001-01-01, true", "9999-12-31, true",
        "0000-12-31, false", "-0001-01-01, false", "+10000-01-01, false", "+999999999-12-31, false"
    })
    void shouldAcceptOnlyYearsFromOneTo9999(LocalDate date, boolean valid) {
        assertThat(validator.isValid(date, null)).isEqualTo(valid);
    }

    @Test
    void shouldIgnoreMissingDate() {
        assertThat(validator.isValid(null, null)).isTrue();
    }
}
