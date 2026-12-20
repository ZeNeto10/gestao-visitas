package br.com.zeneto.api.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.LocalDate;

public class FourDigitYearValidator implements ConstraintValidator<FourDigitYear, LocalDate> {

    @Override
    public boolean isValid(LocalDate date, ConstraintValidatorContext context) {
        return date == null || (date.getYear() >= 1 && date.getYear() <= 9999);
    }
}
