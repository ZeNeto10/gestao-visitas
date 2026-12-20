package br.com.zeneto.api.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Data com ano entre 0001 e 9999. {@code LocalDate} aceita anos até 999999999 (ex.: {@code +99999-01-01}), que o
 * PostgreSQL não consegue armazenar nem comparar.
 */
@Documented
@Constraint(validatedBy = FourDigitYearValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface FourDigitYear {

    String message() default "o ano deve estar entre 0001 e 9999";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
