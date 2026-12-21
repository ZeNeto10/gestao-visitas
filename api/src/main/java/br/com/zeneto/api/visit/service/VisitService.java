package br.com.zeneto.api.visit.service;

import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.shared.persistence.StableOrder;
import br.com.zeneto.api.shared.time.OperationCalendar;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import br.com.zeneto.api.visit.domain.Viewer;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.dto.ScheduleVisitRequest;
import br.com.zeneto.api.visit.dto.VisitFilter;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.dto.VisitSummaryResponse;
import br.com.zeneto.api.visit.mapper.VisitMapper;
import br.com.zeneto.api.visit.repository.VisitRepository;
import br.com.zeneto.api.visit.repository.VisitSpecifications;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class VisitService {

    static final String VISIT_NOT_FOUND = "Visita não encontrada.";
    static final String STORE_NOT_FOUND = "Loja não encontrada.";
    static final String PROMOTER_NOT_FOUND = "Promotor não encontrado.";
    static final String SUPERVISOR_NOT_FOUND = "Supervisor não encontrado.";
    static final String VISIT_ALREADY_SCHEDULED = "Este promotor já tem uma visita a esta loja nesta data.";

    private static final String UNIQUE_VISIT_CONSTRAINT = "uk_visits_promoter_store_date";

    private static final Logger log = LoggerFactory.getLogger(VisitService.class);

    private final VisitRepository visitRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final VisitMapper visitMapper;
    private final OperationCalendar calendar;
    private final Clock clock;

    public VisitService(VisitRepository visitRepository, StoreRepository storeRepository,
            UserRepository userRepository, VisitMapper visitMapper, OperationCalendar calendar, Clock clock) {
        this.visitRepository = visitRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
        this.visitMapper = visitMapper;
        this.calendar = calendar;
        this.clock = clock;
    }

    @Transactional
    public VisitResponse schedule(ScheduleVisitRequest request, UUID supervisorId) {
        // Bloqueios: uma desativação simultânea espera este agendamento, e então cancela a visita criada aqui
        Store store = storeRepository.findByIdForShare(request.storeId())
                .orElseThrow(() -> new ResourceNotFoundException("storeId", STORE_NOT_FOUND));
        User promoter = userRepository.findByIdForShare(request.promoterId())
                .orElseThrow(() -> new ResourceNotFoundException("promoterId", PROMOTER_NOT_FOUND));
        User supervisor = getSupervisor(supervisorId);
        Visit visit = Visit.schedule(store, promoter, supervisor, request.scheduledDate(), request.notes(),
                request.checklist(), calendar.today(), Instant.now(clock));

        if (visitRepository.existsByPromoterIdAndStoreIdAndScheduledDateAndStatusIn(request.promoterId(),
                request.storeId(), request.scheduledDate(), VisitStatus.BLOCKING_NEW_VISIT)) {
            throw new ConflictException("scheduledDate", VISIT_ALREADY_SCHEDULED);
        }
        try {
            return visitMapper.toResponse(visitRepository.saveAndFlush(visit), Viewer.supervisor(supervisorId),
                    calendar.today());
        } catch (DataIntegrityViolationException ex) {
            // Agendamentos simultâneos passam pela consulta acima: o índice único decide.
            if (ConstraintViolations.isViolationOf(ex, UNIQUE_VISIT_CONSTRAINT)) {
                throw new ConflictException("scheduledDate", VISIT_ALREADY_SCHEDULED);
            }
            throw ex;
        }
    }

    /**
     * Lista visitas, sem o checklist.
     *
     * <p>Quem não vê todas as visitas recebe só as próprias, qualquer que seja o filtro de promotor.
     */
    public Page<VisitSummaryResponse> findAll(VisitFilter filter, Viewer viewer, Pageable pageable) {
        Specification<Visit> specification = Specification.allOf(
                VisitSpecifications.promoterIs(viewer.canViewAll() ? filter.promoterId() : viewer.id()),
                VisitSpecifications.scheduledBetween(filter.from(), filter.to()),
                VisitSpecifications.storeIs(filter.storeId()),
                VisitSpecifications.statusIs(filter.status()));
        LocalDate today = calendar.today();
        return visitRepository.findAll(specification, StableOrder.of(pageable))
                .map(visit -> visitMapper.toSummary(visit, viewer, today));
    }

    /** Visitas do promotor na data de hoje, no fuso da operação. */
    public Page<VisitSummaryResponse> findToday(UUID promoterId, Pageable pageable) {
        LocalDate today = calendar.today();
        return findOwnBetween(today, today, promoterId, pageable);
    }

    /** Visitas do promotor na semana atual, de segunda a domingo, incluindo os dias que já passaram. */
    public Page<VisitSummaryResponse> findCurrentWeek(UUID promoterId, Pageable pageable) {
        LocalDate monday = calendar.startOfWeek();
        return findOwnBetween(monday, monday.plusDays(6), promoterId, pageable);
    }

    private Page<VisitSummaryResponse> findOwnBetween(LocalDate from, LocalDate to, UUID promoterId,
            Pageable pageable) {
        return findAll(new VisitFilter(from, to, promoterId, null, null), Viewer.promoter(promoterId), pageable);
    }

    /**
     * Consulta uma visita. Para quem só vê as próprias, a visita de outro promotor é indistinguível de uma
     * inexistente.
     */
    public VisitResponse findById(UUID id, Viewer viewer) {
        return visitRepository.findWithDetailsById(id)
                .filter(visit -> viewer.canViewAll() || visit.belongsTo(viewer.id()))
                .map(visit -> visitMapper.toResponse(visit, viewer, calendar.today()))
                .orElseThrow(() -> new ResourceNotFoundException(VISIT_NOT_FOUND));
    }

    @Transactional
    public VisitResponse cancel(UUID id, UUID supervisorId, String reason) {
        Visit visit = getVisit(id);
        visit.cancel(reason, supervisorId, Instant.now(clock));
        return visitMapper.toResponse(visit, Viewer.supervisor(supervisorId), calendar.today());
    }

    /** @param reason opcional */
    @Transactional
    public VisitResponse miss(UUID id, UUID supervisorId, String reason) {
        Visit visit = getVisit(id);
        visit.miss(reason, supervisorId, calendar.today(), Instant.now(clock));
        return visitMapper.toResponse(visit, Viewer.supervisor(supervisorId), calendar.today());
    }

    /**
     * Encerra uma visita em andamento, no lugar do check-out. Espera uma ação simultânea do promotor: se ela for o
     * check-out, é ele que vale.
     *
     * @param reason opcional
     */
    @Transactional
    public VisitResponse close(UUID id, UUID supervisorId, String reason) {
        visitRepository.findByIdForUpdate(id);
        Visit visit = getVisit(id);
        visit.closeBySupervisor(getSupervisor(supervisorId), reason, Instant.now(clock));
        try (MDC.MDCCloseable _ = MDC.putCloseable("userId", supervisorId.toString());
                MDC.MDCCloseable _ = MDC.putCloseable("visitId", id.toString())) {
            log.info("Visita encerrada pelo supervisor");
        }
        return visitMapper.toResponse(visit, Viewer.supervisor(supervisorId), calendar.today());
    }

    private User getSupervisor(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(SUPERVISOR_NOT_FOUND));
    }

    private Visit getVisit(UUID id) {
        return visitRepository.findWithDetailsById(id)
                .orElseThrow(() -> new ResourceNotFoundException(VISIT_NOT_FOUND));
    }
}
