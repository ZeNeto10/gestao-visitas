package br.com.zeneto.api.visit.validation;

import br.com.zeneto.api.visit.dto.VisitFilter;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class OrderedPeriodValidator implements ConstraintValidator<OrderedPeriod, VisitFilter> {

    @Override
    public boolean isValid(VisitFilter filter, ConstraintValidatorContext context) {
        if (filter.from() == null || filter.to() == null || !filter.from().isAfter(filter.to())) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("from")
                .addConstraintViolation();
        return false;
    }
}
