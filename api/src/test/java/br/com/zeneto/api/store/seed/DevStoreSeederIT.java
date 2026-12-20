package br.com.zeneto.api.store.seed;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class DevStoreSeederIT {

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private DevStoreSeeder seeder;

    @BeforeEach
    void setUp() {
        storeRepository.deleteAllInBatch();
        seed();
    }

    @Test
    void shouldCreateNineActiveStoresAndOneInactive() {
        List<Store> stores = storeRepository.findAll();

        assertThat(stores).hasSize(10);
        assertThat(stores).filteredOn(Store::isActive).hasSize(9);
        assertThat(stores).extracting(Store::getName).doesNotHaveDuplicates();
        assertThat(stores).extracting(Store::getRegion)
                .contains("Centro", "Zona Norte", "Zona Sul", "Zona Leste", "Zona Oeste");
    }

    @Test
    void shouldUseCoordinatesWithinSaoPauloCity() {
        assertThat(storeRepository.findAll()).allSatisfy(store -> {
            assertThat(store.getLatitude()).isBetween(-24.01, -23.35);
            assertThat(store.getLongitude()).isBetween(-46.83, -46.36);
        });
    }

    @Test
    void shouldNotDuplicateWhenRunAgainEvenIfAStoreWasEdited() {
        Store edited = storeRepository.findAll().getFirst();
        edited.updateDetails("Nome Novo", "Rua Nova, 1", "São Paulo", BrazilianState.SP, "Centro");
        storeRepository.saveAndFlush(edited);

        seed();

        assertThat(storeRepository.findAll()).hasSize(10).extracting(Store::getName).contains("Nome Novo");
    }

    @Test
    void shouldSeedEvenWhenDeveloperAlreadyCreatedOtherStores() {
        storeRepository.deleteAllInBatch();
        storeRepository.saveAndFlush(Store.create("Minha Loja", "Rua A, 1", "Santos", BrazilianState.SP, "Litoral",
                -23.96, -46.33, Instant.parse("2026-12-19T15:00:00Z")));

        seed();

        assertThat(storeRepository.count()).isEqualTo(11);
    }

    private void seed() {
        seeder.run(new DefaultApplicationArguments());
    }
}
