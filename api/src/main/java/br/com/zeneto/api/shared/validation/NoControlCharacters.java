package br.com.zeneto.api.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Rejeita caracteres de controle (ex.: byte nulo, quebra de linha) e surrogates isolados em textos de uma linha.
 *
 * <p>O PostgreSQL não armazena o byte nulo, e quebras de linha permitiriam forjar entradas de log.
 * {@code null} é considerado válido (combine com {@code @NotBlank}).
 */
@Documented
@Constraint(validatedBy = {})
@Pattern(regexp = "[^\\p{Cc}\\p{Cs}]*")
@ReportAsSingleViolation
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface NoControlCharacters {

    String message() default "não deve conter caracteres de controle";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
