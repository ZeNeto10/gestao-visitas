package br.com.zeneto.api.visit.repository;

import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface VisitRepository extends JpaRepository<Visit, UUID>, JpaSpecificationExecutor<Visit> {

    boolean existsByPromoterIdAndStoreIdAndScheduledDateAndStatusIn(UUID promoterId, UUID storeId,
            LocalDate scheduledDate, Collection<VisitStatus> statuses);

    @EntityGraph(attributePaths = {"store", "promoter", "supervisor", "checklist"})
    Optional<Visit> findWithDetailsById(UUID id);

    /** Sem o checklist: carregar coleção junto com paginação traria todas as visitas para a memória. */
    @Override
    @EntityGraph(attributePaths = {"store", "promoter", "supervisor"})
    Page<Visit> findAll(Specification<Visit> specification, Pageable pageable);
}
