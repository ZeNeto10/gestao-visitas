package br.com.zeneto.api.visit.repository;

import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VisitRepository extends JpaRepository<Visit, UUID> {

    boolean existsByPromoterIdAndStoreIdAndScheduledDateAndStatusIn(UUID promoterId, UUID storeId,
            LocalDate scheduledDate, Collection<VisitStatus> statuses);

    @EntityGraph(attributePaths = {"store", "promoter", "supervisor", "checklist"})
    Optional<Visit> findWithDetailsById(UUID id);
}
