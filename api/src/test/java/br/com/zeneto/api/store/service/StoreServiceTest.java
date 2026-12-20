package br.com.zeneto.api.store.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.config.CheckInProperties;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.dto.UpdateStoreRequest;
import br.com.zeneto.api.store.mapper.StoreMapper;
import br.com.zeneto.api.store.repository.StoreRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class StoreServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");

    @Mock
    private StoreRepository storeRepository;

    @Mock
    private StoreVisitCanceler visitCanceler;

    private StoreService storeService;

    @BeforeEach
    void setUp() {
        storeService = new StoreService(storeRepository, new StoreMapper(new CheckInProperties(120)), visitCanceler,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void shouldCreateActiveStoreWithClockInstant() {
        when(storeRepository.save(any(Store.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StoreResponse response = storeService.create(new CreateStoreRequest("Mercado Paulista",
                "Avenida Paulista, 1578", "São Paulo", BrazilianState.SP, "Centro", -23.561414, -46.655881,
                200));

        assertThat(response).isEqualTo(new StoreResponse(null, "Mercado Paulista", "Avenida Paulista, 1578",
                "São Paulo", BrazilianState.SP, "Centro", -23.561414, -46.655881, 200, 200, true, NOW));
    }

    @Test
    void shouldReturnActiveStoreToAnyViewer() {
        UUID id = existingStore(true);

        assertThat(storeService.findById(id, false).active()).isTrue();
        assertThat(storeService.findById(id, true).active()).isTrue();
    }

    @Test
    void shouldHideInactiveStoreFromViewerWithoutPermission() {
        UUID id = existingStore(false);

        assertThat(storeService.findById(id, true).active()).isFalse();
        assertThatThrownBy(() -> storeService.findById(id, false))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage(StoreService.STORE_NOT_FOUND);
    }

    @Test
    void shouldThrowNotFoundWhenStoreDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(storeRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> storeService.findById(id, true)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldUpdateOnlyProvidedFields() {
        UUID id = existingStore(true);

        StoreResponse renamed = storeService.update(id,
                new UpdateStoreRequest("Empório", null, null, null, null, null, null, 300, null));
        StoreResponse relocated = storeService.update(id,
                new UpdateStoreRequest(null, null, null, null, null, 10.0, 20.0, null, false));

        assertThat(renamed).isEqualTo(new StoreResponse(null, "Empório", "Rua A, 1", "São Paulo",
                BrazilianState.SP, "Centro", 0, 0, 300, 300, true, NOW));
        assertThat(relocated).isEqualTo(new StoreResponse(null, "Empório", "Rua A, 1", "São Paulo",
                BrazilianState.SP, "Centro", 10, 20, 300, 300, true, NOW));
    }

    @Test
    void shouldReturnToDefaultRadiusOnlyWhenRequested() {
        UUID id = existingStore(true);
        storeService.update(id, new UpdateStoreRequest(null, null, null, null, null, null, null, 300, null));

        StoreResponse response = storeService.update(id,
                new UpdateStoreRequest(null, null, null, null, null, null, null, null, true));

        assertThat(response.checkInRadiusMeters()).isNull();
        assertThat(response.effectiveCheckInRadiusMeters()).isEqualTo(120);
        assertThat(response.name()).isEqualTo("Mercado");
    }

    @Test
    void shouldDeactivateCancelingVisitsAndActivateStore() {
        UUID id = existingStore(true);
        Optional<Store> store = storeRepository.findById(id);
        when(storeRepository.findByIdForUpdate(id)).thenReturn(store);
        when(visitCanceler.cancelFutureVisitsOfStore(id)).thenReturn(3);

        assertThat(storeService.deactivate(id)).isEqualTo(3);
        assertThat(storeService.findById(id, true).active()).isFalse();

        storeService.activate(id);
        assertThat(storeService.findById(id, true).active()).isTrue();
    }

    private UUID existingStore(boolean active) {
        UUID id = UUID.randomUUID();
        Store store = Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", 0, 0, NOW);
        ReflectionTestUtils.setField(store, "active", active);
        when(storeRepository.findById(id)).thenReturn(Optional.of(store));
        return id;
    }
}
