package br.com.zeneto.api.visit.service;

import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.service.StoreVisitCanceler;
import br.com.zeneto.api.user.service.PromoterVisitCanceler;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.repository.VisitRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cancelamento automático das visitas agendadas de hoje em diante. Participa da transação de quem desativa: ou tudo
 * é gravado, ou nada é.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class FutureVisitCanceler implements StoreVisitCanceler, PromoterVisitCanceler {

    static final String STORE_DEACTIVATED = "Cancelamento automático: loja desativada";
    static final String PROMOTER_DEACTIVATED = "Cancelamento automático: promotor desativado";

    private final VisitRepository visitRepository;
    private final OperationCalendar calendar;
    private final Clock clock;

    public FutureVisitCanceler(VisitRepository visitRepository, OperationCalendar calendar, Clock clock) {
        this.visitRepository = visitRepository;
        this.calendar = calendar;
        this.clock = clock;
    }

    @Override
    public int cancelFutureVisitsOfStore(UUID storeId) {
        return cancel(visitRepository.findByStoreIdAndStatusAndScheduledDateGreaterThanEqualOrderById(
                storeId, VisitStatus.SCHEDULED, calendar.today()), STORE_DEACTIVATED);
    }

    @Override
    public int cancelFutureVisitsOfPromoter(UUID promoterId) {
        return cancel(visitRepository.findByPromoterIdAndStatusAndScheduledDateGreaterThanEqualOrderById(
                promoterId, VisitStatus.SCHEDULED, calendar.today()), PROMOTER_DEACTIVATED);
    }

    private int cancel(List<Visit> visits, String reason) {
        Instant now = Instant.now(clock);
        visits.forEach(visit -> visit.cancelAutomatically(reason, now));
        return visits.size();
    }
}
