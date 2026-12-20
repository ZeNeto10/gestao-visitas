package br.com.zeneto.api.shared.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * Limita o tamanho do texto em bytes UTF-8 (não em caracteres).
 *
 * <p>Necessário para senhas: o BCrypt aceita no máximo 72 bytes, e caracteres acentuados ocupam
 * mais de um byte. {@code null} é considerado válido (combine com {@code @NotBlank}).
 */
@Documented
@Constraint(validatedBy = MaxUtf8BytesValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface MaxUtf8Bytes {

    int value();

    String message() default "deve ter no máximo {value} bytes (caracteres acentuados ocupam mais de um byte)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
