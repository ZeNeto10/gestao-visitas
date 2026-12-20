package br.com.zeneto.api.shared.validation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class SortableByValidatorTest {

    private final SortableByValidator validator = new SortableByValidator();

    @BeforeEach
    void setUp() throws NoSuchMethodException {
        validator.initialize(new MethodParameter(getClass().getDeclaredMethod("list", Pageable.class), 0)
                .getParameterAnnotation(SortableBy.class));
    }

    @Test
    void shouldAcceptAllowedPropertiesAndAbsenceOfSort() {
        assertThat(isValid(Sort.by("name").and(Sort.by("createdAt").descending()))).isTrue();
        assertThat(isValid(Sort.unsorted())).isTrue();
        assertThat(validator.isValid(null, null)).isTrue();
    }

    @Test
    void shouldRejectWhenAnyPropertyIsNotAllowed() {
        assertThat(isValid(Sort.by("passwordHash"))).isFalse();
        assertThat(isValid(Sort.by("name", "passwordHash"))).isFalse();
    }

    private boolean isValid(Sort sort) {
        return validator.isValid(PageRequest.of(0, 10, sort), null);
    }

    void list(@SortableBy({"name", "createdAt"}) Pageable pageable) {
        // alvo da anotação usada no teste
    }
}
