package br.com.zeneto.api.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Campos aceitos no parâmetro {@code sort} de uma listagem. Obrigatória em todo {@code Pageable} de controller:
 * sem ela, o Spring Data aceitaria qualquer campo da entidade, inclusive os internos.
 *
 * <pre>{@code
 * list(@SortableBy({"name", "createdAt"}) @PageableDefault(sort = "name") Pageable pageable)
 * }</pre>
 */
@Documented
@Constraint(validatedBy = SortableByValidator.class)
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
public @interface SortableBy {

    String[] value();

    String message() default "ordenação permitida somente por: {value}";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
