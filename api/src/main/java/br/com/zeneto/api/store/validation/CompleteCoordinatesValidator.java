package br.com.zeneto.api.store.validation;

import br.com.zeneto.api.store.dto.UpdateStoreRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class CompleteCoordinatesValidator implements ConstraintValidator<CompleteCoordinates, UpdateStoreRequest> {

    @Override
    public boolean isValid(UpdateStoreRequest request, ConstraintValidatorContext context) {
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
