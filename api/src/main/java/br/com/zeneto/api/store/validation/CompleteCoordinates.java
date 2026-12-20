package br.com.zeneto.api.store.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Latitude e longitude só podem ser alteradas juntas: combinar a coordenada nova com a antiga deixaria a
 * loja em um lugar errado e impediria o check-in.
 */
@Documented
@Constraint(validatedBy = CompleteCoordinatesValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface CompleteCoordinates {

    String message() default "latitude e longitude devem ser informadas juntas";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
