package br.com.zeneto.api.shared.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class ConstraintViolationsTest {

    @Test
    void shouldMatchOnlyTheExpectedConstraint() {
        DataIntegrityViolationException ex = new DataIntegrityViolationException("erro",
                new ConstraintViolationException("erro", new SQLException(), "uk_users_email"));

        assertThat(ConstraintViolations.isViolationOf(ex, "UK_USERS_EMAIL")).isTrue();
        assertThat(ConstraintViolations.isViolationOf(ex, "ck_users_role")).isFalse();
    }

    @Test
    void shouldNotMatchWhenCauseIsNotAConstraintViolation() {
        assertThat(ConstraintViolations.isViolationOf(new DataIntegrityViolationException("erro"), "uk_users_email"))
                .isFalse();
    }
}
