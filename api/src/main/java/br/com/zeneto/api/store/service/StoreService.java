package br.com.zeneto.api.store.service;

import static java.util.Objects.requireNonNullElse;

import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.persistence.StableOrder;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreFilter;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.dto.UpdateStoreRequest;
import br.com.zeneto.api.store.mapper.StoreMapper;
import br.com.zeneto.api.store.repository.StoreRepository;
import br.com.zeneto.api.store.repository.StoreSpecifications;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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
    private final StoreVisitCanceler visitCanceler;
    private final Clock clock;

    public StoreService(StoreRepository storeRepository, StoreMapper storeMapper, StoreVisitCanceler visitCanceler,
            Clock clock) {
        this.storeRepository = storeRepository;
        this.storeMapper = storeMapper;
        this.visitCanceler = visitCanceler;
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
        store.changeCheckInRadius(request.checkInRadiusMeters());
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
        if (StringUtils.hasText(filter.name())) {
            specification = specification.and(StoreSpecifications.nameContains(filter.name()));
        }
        if (StringUtils.hasText(filter.city())) {
            specification = specification.and(StoreSpecifications.cityIs(filter.city()));
        }
        if (StringUtils.hasText(filter.region())) {
            specification = specification.and(StoreSpecifications.regionIs(filter.region()));
        }
        return storeRepository.findAll(specification, StableOrder.of(pageable)).map(storeMapper::toResponse);
    }

    /** Para quem não pode ver inativas, uma loja inativa é indistinguível de uma inexistente. */
    public StoreResponse findById(UUID id, boolean canViewInactive) {
        return storeRepository.findById(id)
                .filter(store -> store.isActive() || canViewInactive)
                .map(storeMapper::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException(STORE_NOT_FOUND));
    }

    /** Altera só os campos informados; coordenadas vêm sempre em par (ver {@code @CompleteCoordinates}). */
    @Transactional
    public StoreResponse update(UUID id, UpdateStoreRequest request) {
        Store store = getStore(id);
        store.updateDetails(
                requireNonNullElse(request.name(), store.getName()),
                requireNonNullElse(request.address(), store.getAddress()),
                requireNonNullElse(request.city(), store.getCity()),
                requireNonNullElse(request.state(), store.getState()),
                requireNonNullElse(request.region(), store.getRegion()));
        if (request.latitude() != null) {
            store.relocate(request.latitude(), request.longitude());
        }
        if (Boolean.TRUE.equals(request.useDefaultCheckInRadius())) {
            store.changeCheckInRadius(null);
        } else if (request.checkInRadiusMeters() != null) {
            store.changeCheckInRadius(request.checkInRadiusMeters());
        }
        return storeMapper.toResponse(store);
    }

    /**
     * Desativa a loja e cancela as visitas agendadas de hoje em diante, na mesma transação.
     *
     * @return quantidade de visitas canceladas
     */
    @Transactional
    public int deactivate(UUID id) {
        storeRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(STORE_NOT_FOUND))
                .deactivate();
        return visitCanceler.cancelFutureVisitsOfStore(id);
    }

    /** Não restaura as visitas canceladas pela desativação. */
    @Transactional
    public void activate(UUID id) {
        getStore(id).activate();
    }

    private Store getStore(UUID id) {
        return storeRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException(STORE_NOT_FOUND));
    }
}
