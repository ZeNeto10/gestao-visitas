package br.com.zeneto.api.visit.repository;

import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface VisitRepository extends JpaRepository<Visit, UUID>, JpaSpecificationExecutor<Visit> {

    boolean existsByPromoterIdAndStoreIdAndScheduledDateAndStatusIn(UUID promoterId, UUID storeId,
            LocalDate scheduledDate, Collection<VisitStatus> statuses);

    boolean existsByPromoterIdAndStatusAndIdNot(UUID promoterId, VisitStatus status, UUID excludedId);

    @EntityGraph(attributePaths = {"store", "promoter", "supervisor", "closedBy", "checklist"})
    Optional<Visit> findWithDetailsById(UUID id);

    /** Bloqueia a visita até o fim da transação: ações simultâneas na mesma visita esperam a vez, sem erro. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT v FROM Visit v WHERE v.id = :id")
    Optional<Visit> findByIdForUpdate(UUID id);

    /**
     * Bloqueia as visitas até o fim da transação, para que um check-in ou cancelamento simultâneo não desfaça a
     * operação em lote. A ordem por id evita deadlock entre desativações simultâneas.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Visit> findByStoreIdAndStatusAndScheduledDateGreaterThanEqualOrderById(UUID storeId, VisitStatus status,
            LocalDate from);

    /** Mesmo bloqueio da consulta por loja. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Visit> findByPromoterIdAndStatusAndScheduledDateGreaterThanEqualOrderById(UUID promoterId,
            VisitStatus status, LocalDate from);

    /** Sem o checklist: carregar coleção junto com paginação traria todas as visitas para a memória. */
    @Override
    @EntityGraph(attributePaths = {"store", "promoter", "supervisor"})
    Page<Visit> findAll(Specification<Visit> specification, Pageable pageable);
}
