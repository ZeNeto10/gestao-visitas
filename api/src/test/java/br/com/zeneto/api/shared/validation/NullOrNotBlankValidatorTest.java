package br.com.zeneto.api.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NullOrNotBlankValidatorTest {

    private final NullOrNotBlankValidator validator = new NullOrNotBlankValidator();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"a", " Centro ", "\nCentro\n"})
    void shouldAcceptMissingOrFilledText(String value) {
        assertThat(validator.isValid(value, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\r\n"})
    void shouldRejectBlankText(String value) {
        assertThat(validator.isValid(value, null)).isFalse();
    }
}
