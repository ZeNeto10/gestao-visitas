package br.com.zeneto.api.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CompleteCoordinatesValidator implements ConstraintValidator<CompleteCoordinates, OptionalCoordinates> {

    @Override
    public boolean isValid(OptionalCoordinates request, ConstraintValidatorContext context) {
        boolean latitudeMissing = request.latitude() == null;
        boolean longitudeMissing = request.longitude() == null;
        if (latitudeMissing == longitudeMissing) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode(latitudeMissing ? "latitude" : "longitude")
                .addConstraintViolation();
        return false;
    }
}
