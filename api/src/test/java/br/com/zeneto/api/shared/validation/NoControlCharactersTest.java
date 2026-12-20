package br.com.zeneto.api.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NoControlCharactersTest {

    record Sample(@NoControlCharacters String value) {
    }

    @ParameterizedTest
    @ValueSource(strings = {"An\u0000a", "Ana\nLima", "Ana\t", "\u0085", "\uD83D"})
    void shouldRejectControlCharactersAndLoneSurrogates(String value) {
        assertThat(validate(value)).singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("não deve conter caracteres de controle");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "José D'Ávila-Conceição", "李小龍", "Ana 🙂"})
    void shouldAcceptRegularText(String value) {
        assertThat(validate(value)).isEmpty();
    }

    @Test
    void shouldAcceptNull() {
        assertThat(validate(null)).isEmpty();
    }

    private static Set<ConstraintViolation<Sample>> validate(String value) {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            return factory.getValidator().validate(new Sample(value));
        }
    }
}
