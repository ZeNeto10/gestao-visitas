package br.com.zeneto.api.store.seed;

import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Lojas para desenvolvimento local: nomes fictícios em endereços públicos reais de São Paulo.
 *
 * <p>Coordenadas: © colaboradores do OpenStreetMap (ODbL), consultadas no Nominatim em 2026-12-19 e
 * arredondadas para 6 casas decimais.
 *
 * <p>Idempotente: não faz nada se alguma loja do seed já existir, mesmo que tenha sido editada.
 */
@Component
@Profile("dev & !prod")
public class DevStoreSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevStoreSeeder.class);

    private static final List<SeedStore> STORES = List.of(
            new SeedStore("Mercado Aurora", "Avenida Paulista, 1578", "Centro", -23.561498, -46.655964, true),
            new SeedStore("Empório Marco Zero", "Praça da Sé", "Centro", -23.550390, -46.633081, true),
            new SeedStore("Atacado Cantareira", "Rua da Cantareira, 306", "Centro", -23.541733, -46.629524, true),
            new SeedStore("Mercado Cruzeiro", "Avenida Cruzeiro do Sul, 1800", "Zona Norte",
                    -23.516597, -46.624100, true),
            new SeedStore("Empório Santana", "Praça Heróis da Força Expedicionária Brasileira", "Zona Norte",
                    -23.504967, -46.628069, true),
            new SeedStore("Mercado Batata", "Largo da Batata", "Zona Oeste", -23.566145, -46.694010, true),
            new SeedStore("Empório Pacaembu", "Praça Charles Miller", "Zona Oeste", -23.543282, -46.665714, true),
            new SeedStore("Atacado Ipiranga", "Avenida Nazaré, 1000", "Zona Sul", -23.593284, -46.610324, true),
            new SeedStore("Mercado Tatuapé", "Praça Sílvio Romero", "Zona Leste", -23.545485, -46.573510, true),
            new SeedStore("Atacado São Miguel", "Praça Padre Aleixo Monteiro Mafra", "Zona Leste",
                    -23.491621, -46.445371, false));

    private final StoreRepository storeRepository;
    private final Clock clock;

    public DevStoreSeeder(StoreRepository storeRepository, Clock clock) {
        this.storeRepository = storeRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (storeRepository.existsByAddressIn(STORES.stream().map(SeedStore::address).toList())) {
            return;
        }
        Instant now = Instant.now(clock);
        storeRepository.saveAll(STORES.stream().map(store -> store.toEntity(now)).toList());
        log.info("Seed de desenvolvimento: {} lojas criadas", STORES.size());
    }

    private record SeedStore(String name, String address, String region, double latitude, double longitude,
            boolean active) {

        Store toEntity(Instant createdAt) {
            Store store = Store.create(name, address, "São Paulo", BrazilianState.SP, region, latitude, longitude,
                    createdAt);
            if (!active) {
                store.deactivate();
            }
            return store;
        }
    }
}
