package br.com.zeneto.api.store.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.mapper.StoreMapper;
import br.com.zeneto.api.store.repository.StoreRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class StoreServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");

    @Mock
    private StoreRepository storeRepository;

    @Test
    void shouldCreateActiveStoreWithClockInstant() {
        StoreService storeService =
                new StoreService(storeRepository, new StoreMapper(), Clock.fixed(NOW, ZoneOffset.UTC));
        when(storeRepository.save(any(Store.class))).thenAnswer(invocation -> invocation.getArgument(0));

        StoreResponse response = storeService.create(new CreateStoreRequest("Mercado Paulista",
                "Avenida Paulista, 1578", "São Paulo", BrazilianState.SP, "Centro", -23.561414, -46.655881));

        assertThat(response).isEqualTo(new StoreResponse(null, "Mercado Paulista", "Avenida Paulista, 1578",
                "São Paulo", BrazilianState.SP, "Centro", -23.561414, -46.655881, true, NOW));
    }
}
