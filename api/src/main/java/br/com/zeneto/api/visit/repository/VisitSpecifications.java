package br.com.zeneto.api.visit.repository;

import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.domain.VisitStatus;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Filtros da listagem de visitas. Um valor nulo não filtra. */
public final class VisitSpecifications {

    private VisitSpecifications() {
    }

    /** Período inclusivo nas duas pontas. */
    public static Specification<Visit> scheduledBetween(LocalDate from, LocalDate to) {
        Specification<Visit> start = from == null ? Specification.unrestricted()
                : (root, _, builder) -> builder.greaterThanOrEqualTo(root.get("scheduledDate"), from);
        Specification<Visit> end = to == null ? Specification.unrestricted()
                : (root, _, builder) -> builder.lessThanOrEqualTo(root.get("scheduledDate"), to);
        return start.and(end);
    }

    public static Specification<Visit> promoterIs(UUID promoterId) {
        return promoterId == null ? Specification.unrestricted()
                : (root, _, builder) -> builder.equal(root.get("promoter").get("id"), promoterId);
    }

    public static Specification<Visit> storeIs(UUID storeId) {
        return storeId == null ? Specification.unrestricted()
                : (root, _, builder) -> builder.equal(root.get("store").get("id"), storeId);
    }

    public static Specification<Visit> statusIs(VisitStatus status) {
        return status == null ? Specification.unrestricted()
                : (root, _, builder) -> builder.equal(root.get("status"), status);
    }
}
