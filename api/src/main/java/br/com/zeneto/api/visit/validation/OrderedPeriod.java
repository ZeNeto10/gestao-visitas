package br.com.zeneto.api.visit.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Início do período ({@code from}) não pode ser posterior ao fim ({@code to}); qualquer um dos dois pode faltar. */
@Documented
@Constraint(validatedBy = OrderedPeriodValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface OrderedPeriod {

    String message() default "a data inicial não pode ser posterior à data final (to)";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
