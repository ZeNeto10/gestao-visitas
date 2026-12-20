package br.com.zeneto.api.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Set;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public class SortableByValidator implements ConstraintValidator<SortableBy, Pageable> {

    private Set<String> allowedProperties;

    @Override
    public void initialize(SortableBy constraint) {
        this.allowedProperties = Set.of(constraint.value());
    }

    @Override
    public boolean isValid(Pageable pageable, ConstraintValidatorContext context) {
        return pageable == null
                || pageable.getSort().stream().map(Sort.Order::getProperty).allMatch(allowedProperties::contains);
    }
}
