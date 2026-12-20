package br.com.zeneto.api.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Latitude e longitude opcionais, mas sempre juntas: uma sem a outra não indica um lugar. */
@Documented
@Constraint(validatedBy = CompleteCoordinatesValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface CompleteCoordinates {

    String message() default "latitude e longitude devem ser informadas juntas";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
