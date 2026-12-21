package br.com.zeneto.api.visit.mapper;

import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.visit.domain.Viewer;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.dto.VisitSummaryResponse;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

@Component
public class VisitMapper {

    /** @param today data atual no fuso da operação, para as ações permitidas */
    public VisitResponse toResponse(Visit visit, Viewer viewer, LocalDate today) {
        return new VisitResponse(
                visit.getId(),
                toStore(visit.getStore()),
                toReference(visit.getPromoter()),
                toReference(visit.getSupervisor()),
                visit.getScheduledDate(),
                visit.getStatus(),
                visit.allowedActionsFor(viewer, today),
                visit.getStatusReason(),
                visit.getNotes(),
                visit.getChecklist().stream()
                        .map(item -> new VisitResponse.Item(item.getId(), item.getDescription(), item.isDone()))
                        .toList(),
                toCheckIn(visit),
                toCheckOut(visit),
                visit.isClosedBySupervisor(),
                toClosure(visit),
                toDismissal(visit),
                visit.isCompletedWithPendingItems(),
                visit.getPendingItemsCount(),
                visit.getCreatedAt());
    }

    /** @param today data atual no fuso da operação, para as ações permitidas */
    public VisitSummaryResponse toSummary(Visit visit, Viewer viewer, LocalDate today) {
        return new VisitSummaryResponse(
                visit.getId(),
                toStore(visit.getStore()),
                toReference(visit.getPromoter()),
                toReference(visit.getSupervisor()),
                visit.getScheduledDate(),
                visit.getStatus(),
                visit.allowedActionsFor(viewer, today),
                visit.getNotes(),
                visit.isCompletedWithPendingItems(),
                visit.getPendingItemsCount(),
                visit.isClosedBySupervisor(),
                visit.getCreatedAt());
    }

    private static VisitResponse.CheckIn toCheckIn(Visit visit) {
        if (visit.getCheckInAt() == null) {
            return null;
        }
        Double distance = visit.getCheckInDistanceMeters();
        return new VisitResponse.CheckIn(visit.getCheckInAt(), visit.getCheckInLatitude(),
                visit.getCheckInLongitude(), visit.getCheckInAccuracyMeters(),
                // Arredonda para cima, como a recusa do check-in: 100,2 m não pode aparecer como "100 m"
                distance == null ? null : (int) Math.ceil(distance), visit.getCheckInRadiusMeters());
    }

    private static VisitResponse.CheckOut toCheckOut(Visit visit) {
        return visit.getCheckOutAt() == null ? null : new VisitResponse.CheckOut(visit.getCheckOutAt(),
                visit.getCheckOutLatitude(), visit.getCheckOutLongitude(), visit.getCheckOutAccuracyMeters());
    }

    private static VisitResponse.Closure toClosure(Visit visit) {
        return visit.isClosedBySupervisor()
                ? new VisitResponse.Closure(visit.getClosedAt(), toReference(visit.getClosedBy())) : null;
    }

    private static VisitResponse.Dismissal toDismissal(Visit visit) {
        return visit.getDismissedAt() == null ? null
                : new VisitResponse.Dismissal(visit.getDismissedAt(), visit.getDismissedById());
    }

    private static VisitResponse.StoreReference toStore(Store store) {
        return new VisitResponse.StoreReference(
                store.getId(), store.getName(), store.getAddress(), store.getCity(), store.getState());
    }

    private static VisitResponse.Reference toReference(User user) {
        return new VisitResponse.Reference(user.getId(), user.getName());
    }
}
