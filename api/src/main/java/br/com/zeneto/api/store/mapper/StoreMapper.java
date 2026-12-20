package br.com.zeneto.api.store.mapper;

import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.StoreResponse;
import org.springframework.stereotype.Component;

@Component
public class StoreMapper {

    public StoreResponse toResponse(Store store) {
        return new StoreResponse(
                store.getId(),
                store.getName(),
                store.getAddress(),
                store.getCity(),
                store.getState(),
                store.getRegion(),
                store.getLatitude(),
                store.getLongitude(),
                store.getCheckInRadiusMeters(),
                store.isActive(),
                store.getCreatedAt());
    }
}
