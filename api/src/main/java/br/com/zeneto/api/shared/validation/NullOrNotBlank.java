package br.com.zeneto.api.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Texto opcional em alterações parciais: pode faltar, mas, se informado, não pode estar em branco.
 *
 * <p>Não usa {@code @Pattern}: o OpenAPI só mostra um por campo, e, junto com {@code @NoControlCharacters}, a escolha
 * entre os dois variava a cada execução.
 */
@Documented
@Constraint(validatedBy = NullOrNotBlankValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface NullOrNotBlank {

    String message() default "não deve estar em branco";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
