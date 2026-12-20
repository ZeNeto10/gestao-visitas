package br.com.zeneto.api.visit.domain;

import java.util.Set;

/** Situação da visita. */
public enum VisitStatus {
    SCHEDULED,
    IN_PROGRESS,
    COMPLETED,
    MISSED,
    CANCELED;

    /**
     * Situações que impedem outra visita do mesmo promotor, na mesma loja e no mesmo dia.
     * Deve coincidir com o índice único {@code uk_visits_promoter_store_date}.
     */
    public static final Set<VisitStatus> BLOCKING_NEW_VISIT = Set.of(SCHEDULED, IN_PROGRESS, COMPLETED);

    /**
     * Máquina de estados da visita. Uma visita em andamento não pode ser cancelada: o check-in aconteceu de fato e
     * faz parte do histórico.
     */
    public boolean canChangeTo(VisitStatus target) {
        return switch (this) {
            case SCHEDULED -> target == IN_PROGRESS || target == CANCELED || target == MISSED;
            case IN_PROGRESS -> target == COMPLETED;
            case COMPLETED, MISSED, CANCELED -> false;
        };
    }
}
