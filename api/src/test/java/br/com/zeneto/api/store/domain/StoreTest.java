package br.com.zeneto.api.store.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class StoreTest {

    private static final Instant NOW = Instant.parse("2026-12-19T15:00:00Z");

    @Test
    void shouldCreateActiveStoreWithTrimmedTexts() {
        Store store = Store.create(" Mercado Paulista ", " Avenida Paulista, 1578 ", " São Paulo ",
                BrazilianState.SP, " Centro ", -23.561414, -46.655881, NOW);

        assertThat(store.getId()).isNull();
        assertThat(store.getName()).isEqualTo("Mercado Paulista");
        assertThat(store.getAddress()).isEqualTo("Avenida Paulista, 1578");
        assertThat(store.getCity()).isEqualTo("São Paulo");
        assertThat(store.getState()).isEqualTo(BrazilianState.SP);
        assertThat(store.getRegion()).isEqualTo("Centro");
        assertThat(store.getLatitude()).isEqualTo(-23.561414);
        assertThat(store.getLongitude()).isEqualTo(-46.655881);
        assertThat(store.isActive()).isTrue();
        assertThat(store.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldCoverAllFederativeUnits() {
        assertThat(BrazilianState.values()).hasSize(27);
    }
}
