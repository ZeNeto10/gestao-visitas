package br.com.zeneto.api.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

class MaxUtf8BytesValidatorTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    record Sample(@MaxUtf8Bytes(4) String value) {
    }

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void shouldAcceptNullValue() {
        assertThat(VALIDATOR.validate(new Sample(null))).isEmpty();
    }

    @Test
    void shouldAcceptValueWithinByteLimit() {
        assertThat(VALIDATOR.validate(new Sample("abcd"))).isEmpty();
    }

    @Test
    void shouldRejectValueWhoseMultiByteCharactersExceedByteLimit() {
        // 3 caracteres, mas 6 bytes em UTF-8
        Set<ConstraintViolation<Sample>> violations = VALIDATOR.validate(new Sample("ççç"));

        assertThat(violations).singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("deve ter no máximo 4 bytes (caracteres acentuados ocupam mais de um byte)");
    }
}
