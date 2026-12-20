package br.com.zeneto.api.visit.mapper;

import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.visit.domain.Visit;
import br.com.zeneto.api.visit.dto.VisitResponse;
import org.springframework.stereotype.Component;

@Component
public class VisitMapper {

    public VisitResponse toResponse(Visit visit) {
        return new VisitResponse(
                visit.getId(),
                new VisitResponse.Reference(visit.getStore().getId(), visit.getStore().getName()),
                toReference(visit.getPromoter()),
                toReference(visit.getSupervisor()),
                visit.getScheduledDate(),
                visit.getStatus(),
                visit.getNotes(),
                visit.getChecklist().stream()
                        .map(item -> new VisitResponse.Item(item.getId(), item.getDescription(), item.isDone()))
                        .toList(),
                visit.getCreatedAt());
    }

    private static VisitResponse.Reference toReference(User user) {
        return new VisitResponse.Reference(user.getId(), user.getName());
    }
}
