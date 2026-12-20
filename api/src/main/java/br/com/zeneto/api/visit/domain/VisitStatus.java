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
}
