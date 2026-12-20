package br.com.zeneto.api.store.service;

import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreFilter;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.mapper.StoreMapper;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.store.repository.StoreSpecifications;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@Transactional(readOnly = true)
public class StoreService {

    static final String STORE_NOT_FOUND = "Loja não encontrada.";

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

    /**
     * Lista só lojas ativas, salvo pedido explícito pelas inativas de quem pode vê-las.
     *
     * @param canViewInactive se {@code false}, o filtro {@code active} é ignorado
     */
    public Page<StoreResponse> findAll(StoreFilter filter, boolean canViewInactive, Pageable pageable) {
        boolean active = !canViewInactive || !Boolean.FALSE.equals(filter.active());
        Specification<Store> specification = StoreSpecifications.activeIs(active);
        if (StringUtils.hasText(filter.city())) {
            specification = specification.and(StoreSpecifications.cityIs(filter.city()));
        }
        if (StringUtils.hasText(filter.region())) {
            specification = specification.and(StoreSpecifications.regionIs(filter.region()));
        }
        return storeRepository.findAll(specification, withStableOrder(pageable)).map(storeMapper::toResponse);
    }

    /** Para quem não pode ver inativas, uma loja inativa é indistinguível de uma inexistente. */
    public StoreResponse findById(UUID id, boolean canViewInactive) {
        return storeRepository.findById(id)
                .filter(store -> store.isActive() || canViewInactive)
                .map(storeMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(STORE_NOT_FOUND));
    }

    /** Desempata pelo id: lojas com o mesmo nome poderiam se repetir ou sumir entre páginas. */
    private static Pageable withStableOrder(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id")));
    }
}
