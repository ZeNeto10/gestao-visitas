package br.com.zeneto.api.visit.domain;

/** Faixa de risco de uma visita não ser realizada, definida pelo serviço de previsão (ADR 0009). */
public enum RiskLevel {
    LOW,
    MEDIUM,
    HIGH,
    /** Sem previsão: serviço indisponível ou dados insuficientes. */
    UNKNOWN
}
