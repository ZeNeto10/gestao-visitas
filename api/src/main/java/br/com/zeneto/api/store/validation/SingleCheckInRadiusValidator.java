package br.com.zeneto.api.store.validation;

import br.com.zeneto.api.store.dto.UpdateStoreRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class SingleCheckInRadiusValidator implements ConstraintValidator<SingleCheckInRadius, UpdateStoreRequest> {

    @Override
    public boolean isValid(UpdateStoreRequest request, ConstraintValidatorContext context) {
        if (!Boolean.TRUE.equals(request.useDefaultCheckInRadius()) || request.checkInRadiusMeters() == null) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("useDefaultCheckInRadius")
                .addConstraintViolation();
        return false;
    }
}
