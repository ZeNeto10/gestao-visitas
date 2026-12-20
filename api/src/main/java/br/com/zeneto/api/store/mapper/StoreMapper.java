package br.com.zeneto.api.store.mapper;

import br.com.zeneto.api.config.CheckInProperties;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.StoreResponse;
import org.springframework.stereotype.Component;

@Component
public class StoreMapper {

    private final int defaultCheckInRadiusMeters;

    public StoreMapper(CheckInProperties checkInProperties) {
        this.defaultCheckInRadiusMeters = checkInProperties.defaultRadiusMeters();
    }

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
                store.effectiveCheckInRadiusMeters(defaultCheckInRadiusMeters),
                store.isActive(),
                store.getCreatedAt());
    }
}
