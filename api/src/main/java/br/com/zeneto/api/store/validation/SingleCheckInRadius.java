package br.com.zeneto.api.store.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Um raio próprio e o pedido para voltar ao padrão não podem vir na mesma alteração. */
@Documented
@Constraint(validatedBy = SingleCheckInRadiusValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface SingleCheckInRadius {

    String message() default "não pode ser verdadeiro junto com um raio em checkInRadiusMeters";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
