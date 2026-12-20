package br.com.zeneto.api.visit.service;

import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitRisk;
import br.com.zeneto.api.visit.domain.VisitRiskPredictor;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** Implementação provisória, até o serviço de ML existir: o risco é sempre desconhecido (ADR 0009). */
@Component
class UnknownVisitRiskPredictor implements VisitRiskPredictor {

    @Override
    public Map<UUID, VisitRisk> predict(List<Visit> visits) {
        return visits.stream().collect(Collectors.toMap(Visit::getId, _ -> VisitRisk.UNKNOWN, (risk, _) -> risk));
    }
}
