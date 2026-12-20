package br.com.zeneto.api.visit.domain;

/**
 * Previsão de que uma visita não seja realizada. É só uma recomendação: nenhuma regra de negócio depende dela.
 *
 * @param level faixa de risco
 * @param noShowProbability probabilidade de não realização, de 0 a 1; nula somente no risco desconhecido
 */
public record VisitRisk(RiskLevel level, Double noShowProbability) {

    public static final VisitRisk UNKNOWN = new VisitRisk(RiskLevel.UNKNOWN, null);

    public VisitRisk {
        if (level == null) {
            throw new IllegalArgumentException("level é obrigatório");
        }
        if ((level == RiskLevel.UNKNOWN) != (noShowProbability == null)) {
            throw new IllegalArgumentException("noShowProbability deve ser nula somente no risco desconhecido");
        }
        // Escrito pela faixa válida para também recusar NaN
        if (noShowProbability != null && !(noShowProbability >= 0 && noShowProbability <= 1)) {
            throw new IllegalArgumentException("noShowProbability deve estar entre 0 e 1");
        }
    }
}
