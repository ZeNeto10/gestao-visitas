package br.com.zeneto.api.shared.persistence;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

/** Identifica qual constraint do banco causou uma violação de integridade. */
public final class ConstraintViolations {

    private ConstraintViolations() {
    }

    /**
     * Permite traduzir para uma mensagem de negócio só a violação esperada; qualquer outra deve ser
     * relançada, para não ser apresentada ao usuário com um motivo falso.
     */
    public static boolean isViolationOf(DataIntegrityViolationException ex, String constraintName) {
        return ex.getCause() instanceof ConstraintViolationException violation
                && constraintName.equalsIgnoreCase(violation.getConstraintName());
    }
}
