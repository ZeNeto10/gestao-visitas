package br.com.zeneto.api.store.service;

import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.mapper.StoreMapper;
import br.com.zeneto.api.store.repository.StoreRepository;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StoreService {

    private final StoreRepository storeRepository;
    private final StoreMapper storeMapper;
    private final Clock clock;

    public StoreService(StoreRepository storeRepository, StoreMapper storeMapper, Clock clock) {
        this.storeRepository = storeRepository;
        this.storeMapper = storeMapper;
        this.clock = clock;
    }

    @Transactional
    public StoreResponse create(CreateStoreRequest request) {
        Store store = Store.create(
                request.name(),
                request.address(),
                request.city(),
                request.state(),
                request.region(),
                request.latitude(),
                request.longitude(),
                Instant.now(clock));
        return storeMapper.toResponse(storeRepository.save(store));
    }
}
