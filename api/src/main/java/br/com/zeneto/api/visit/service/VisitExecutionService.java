package br.com.zeneto.api.visit.service;

import br.com.zeneto.api.config.CheckInProperties;
import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.CheckInLocation;
import br.com.zeneto.api.visit.domain.CheckOutLocation;
import br.com.zeneto.api.visit.domain.Viewer;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.dto.CheckInRequest;
import br.com.zeneto.api.visit.dto.CheckOutRequest;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.mapper.VisitMapper;
import br.com.zeneto.api.visit.repository.VisitRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ações do promotor durante a visita.
 *
 * <p>Toda ação confere no banco se quem a executa ainda é um promotor ativo: o token continua válido por um tempo
 * depois da desativação (ADR 0006).
 */
@Service
public class VisitExecutionService {

    static final String NOT_ACTIVE_PROMOTER = "Seu usuário não está mais ativo como promotor.";
    static final String ANOTHER_VISIT_IN_PROGRESS =
            "Você já tem uma visita em andamento. Faça o check-out dela antes de iniciar outra.";

    private static final String ONE_IN_PROGRESS_CONSTRAINT = "uk_visits_promoter_in_progress";
    private static final Logger log = LoggerFactory.getLogger(VisitExecutionService.class);

    private final VisitRepository visitRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final VisitMapper visitMapper;
    private final OperationCalendar calendar;
    private final Clock clock;
    private final int defaultRadiusMeters;

    public VisitExecutionService(VisitRepository visitRepository, UserRepository userRepository,
            EntityManager entityManager, VisitMapper visitMapper, OperationCalendar calendar, Clock clock,
            CheckInProperties checkInProperties) {
        this.visitRepository = visitRepository;
        this.userRepository = userRepository;
        this.entityManager = entityManager;
        this.visitMapper = visitMapper;
        this.calendar = calendar;
        this.clock = clock;
        this.defaultRadiusMeters = checkInProperties.defaultRadiusMeters();
    }

    @Transactional
    public VisitResponse checkIn(UUID visitId, UUID promoterId, CheckInRequest request) {
        return logged("Check-in", visitId, promoterId, () -> start(visitId, promoterId, request));
    }

    /** @param request localização opcional; nula se não informada */
    @Transactional
    public VisitResponse checkOut(UUID visitId, UUID promoterId, CheckOutRequest request) {
        return logged("Check-out", visitId, promoterId, () -> {
            requireActivePromoter(promoterId);
            Visit visit = lockOwnVisit(visitId, promoterId);
            visit.checkOut(request == null ? CheckOutLocation.UNKNOWN
                    : new CheckOutLocation(request.latitude(), request.longitude(), request.accuracy()),
                    Instant.now(clock));
            return visitMapper.toResponse(visit, Viewer.promoter(promoterId), calendar.today());
        });
    }

    /** Cada mudança incrementa a versão da visita, para que outra alteração feita com dados antigos seja recusada. */
    @Transactional
    public VisitResponse markChecklistItem(UUID visitId, UUID itemId, UUID promoterId, boolean done) {
        requireActivePromoter(promoterId);
        Visit visit = lockOwnVisit(visitId, promoterId);
        if (visit.markItem(itemId, done)) {
            // O modo otimista seria ignorado: a visita já tem um bloqueio mais forte
            entityManager.lock(visit, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        }
        return visitMapper.toResponse(visit, Viewer.promoter(promoterId), calendar.today());
    }

    private VisitResponse start(UUID visitId, UUID promoterId, CheckInRequest request) {
        requireActivePromoter(promoterId);
        Visit visit = getOwnVisit(visitId, promoterId);
        // Antes da mudança de estado: depois dela, a consulta gravaria a visita e esbarraria no índice único
        boolean anotherInProgress = visitRepository.existsByPromoterIdAndStatusAndIdNot(
                promoterId, VisitStatus.IN_PROGRESS, visitId);
        visit.checkIn(new CheckInLocation(request.latitude(), request.longitude(), request.accuracy()),
                defaultRadiusMeters, calendar.today(), Instant.now(clock));
        if (anotherInProgress) {
            throw new BusinessRuleException(ANOTHER_VISIT_IN_PROGRESS);
        }
        try {
            visitRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            // Check-ins simultâneos passam pela consulta acima: o índice único decide.
            if (ConstraintViolations.isViolationOf(ex, ONE_IN_PROGRESS_CONSTRAINT)) {
                throw new BusinessRuleException(ANOTHER_VISIT_IN_PROGRESS);
            }
            throw ex;
        }
        return visitMapper.toResponse(visit, Viewer.promoter(promoterId), calendar.today());
    }

    /** Os logs não incluem coordenadas: a localização do promotor é um dado pessoal. */
    private static VisitResponse logged(String action, UUID visitId, UUID promoterId,
            Supplier<VisitResponse> execution) {
        try (MDC.MDCCloseable _ = MDC.putCloseable("userId", promoterId.toString());
                MDC.MDCCloseable _ = MDC.putCloseable("visitId", visitId.toString())) {
            try {
                VisitResponse response = execution.get();
                log.info("{} realizado", action);
                return response;
            } catch (BusinessRuleException | ForbiddenActionException ex) {
                log.atWarn().addKeyValue("reason", ex.getMessage()).log("{} recusado", action);
                throw ex;
            }
        }
    }

    /** Espera outra ação em andamento na mesma visita e lê o estado que ela deixou. */
    private Visit lockOwnVisit(UUID visitId, UUID promoterId) {
        visitRepository.findByIdForUpdate(visitId);
        return getOwnVisit(visitId, promoterId);
    }

    /** O bloqueio faz uma desativação simultânea esperar o fim desta ação, ou o contrário. */
    private void requireActivePromoter(UUID userId) {
        userRepository.findByIdForShare(userId)
                .filter(User::isActive)
                .filter(user -> user.getRole() == Role.PROMOTER)
                .orElseThrow(() -> new ForbiddenActionException(NOT_ACTIVE_PROMOTER));
    }

    /** A visita de outro promotor é indistinguível de uma inexistente. */
    private Visit getOwnVisit(UUID visitId, UUID promoterId) {
        return visitRepository.findWithDetailsById(visitId)
                .filter(visit -> visit.belongsTo(promoterId))
                .orElseThrow(() -> new ResourceNotFoundException(VisitService.VISIT_NOT_FOUND));
    }
}
