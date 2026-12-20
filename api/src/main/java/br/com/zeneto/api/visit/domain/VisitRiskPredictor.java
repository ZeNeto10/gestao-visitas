package br.com.zeneto.api.visit.domain;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Porta para o serviço de previsão de risco (contrato e comportamento em falhas no ADR 0009).
 *
 * <p>Uma implementação nunca lança exceção por falha da previsão: serviço fora do ar, lento ou com resposta inválida
 * resulta em {@link VisitRisk#UNKNOWN}.
 */
public interface VisitRiskPredictor {

    /**
     * Prevê o risco de várias visitas de uma vez, para uma listagem não gerar uma chamada por visita.
     *
     * @return o risco de cada visita recebida, pelo id, sem omitir nenhuma
     */
    Map<UUID, VisitRisk> predict(List<Visit> visits);
}
