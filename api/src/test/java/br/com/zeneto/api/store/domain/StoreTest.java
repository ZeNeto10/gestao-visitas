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

    @Test
    void shouldUseOwnRadiusOrDefault() {
        Store store = Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", -23.5, -46.6, NOW);

        assertThat(store.effectiveCheckInRadiusMeters(120)).isEqualTo(120);

        store.changeCheckInRadius(250);
        assertThat(store.effectiveCheckInRadiusMeters(120)).isEqualTo(250);

        store.changeCheckInRadius(null);
        assertThat(store.effectiveCheckInRadiusMeters(120)).isEqualTo(120);
    }

    @Test
    void shouldUpdateDetailsRelocateAndToggleActive() {
        Store store = Store.create("Mercado", "Rua A, 1", "São Paulo", BrazilianState.SP, "Centro", -23.5, -46.6, NOW);

        store.updateDetails(" Empório ", " Rua B, 2 ", " Niterói ", BrazilianState.RJ, " Leste ");
        store.relocate(-22.9, -43.1);
        store.deactivate();

        assertThat(store).extracting(Store::getName, Store::getAddress, Store::getCity, Store::getState,
                        Store::getRegion, Store::getLatitude, Store::getLongitude, Store::isActive)
                .containsExactly("Empório", "Rua B, 2", "Niterói", BrazilianState.RJ, "Leste", -22.9, -43.1, false);

        assertThat(store.getCheckInRadiusMeters()).isNull();
        store.changeCheckInRadius(250);
        assertThat(store.getCheckInRadiusMeters()).isEqualTo(250);

        store.activate();
        assertThat(store.isActive()).isTrue();
    }
}
