package br.com.zeneto.api.store.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import com.jayway.jsonpath.JsonPath;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class StoreQueryIT {

    private static final String STORES = "/api/v1/stores";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Store inactive;

    @BeforeEach
    void setUp() {
        storeRepository.deleteAllInBatch();
        save("Mercado Paulista", "São Paulo", BrazilianState.SP, "Centro");
        save("Atacado Santana", "São Paulo", BrazilianState.SP, "Zona Norte");
        save("Empório Carioca", "Rio de Janeiro", BrazilianState.RJ, "Centro");
        inactive = save("Loja Fechada", "São Paulo", BrazilianState.SP, "Centro");
        transactionTemplate.executeWithoutResult(_ ->
                jdbcTemplate.update("UPDATE stores SET active = FALSE WHERE id = ?", inactive.getId()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "SUPERVISOR", "PROMOTER"})
    void shouldListOnlyActiveStoresSortedByNameByDefault(String role) {
        assertThat(names(list(role, ""))).containsExactly("Atacado Santana", "Empório Carioca", "Mercado Paulista");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "SUPERVISOR"})
    void shouldListOnlyInactiveStoresWhenRequestedByAllowedRoles(String role) {
        assertThat(names(list(role, "?active=false"))).containsExactly("Loja Fechada");
        assertThat(names(list(role, "?active=true"))).hasSize(3).doesNotContain("Loja Fechada");
    }

    @Test
    void shouldIgnoreActiveFilterForPromoter() {
        assertThat(names(list("PROMOTER", "?active=false")))
                .containsExactly("Atacado Santana", "Empório Carioca", "Mercado Paulista");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "?city=São Paulo              | Atacado Santana;Mercado Paulista",
        "?city=SÃO PAULO              | Atacado Santana;Mercado Paulista",
        "?city=sao paulo              | Atacado Santana;Mercado Paulista",
        "?city= Sáo Páulo             | Atacado Santana;Mercado Paulista",
        "?city=sao paulo&region=ZONA NORTE | Atacado Santana",
        "?city=sao paulo&active=false | Loja Fechada",
        "?region=centro               | Empório Carioca;Mercado Paulista",
        "?city=são paulo&region=Centro| Mercado Paulista",
        "?city=São Paulo&active=false | Loja Fechada",
        "?city=&region=               | Atacado Santana;Empório Carioca;Mercado Paulista"
    })
    void shouldCombineFiltersIgnoringCaseAndAccents(String query, String expected) {
        assertThat(names(list("SUPERVISOR", query))).containsExactly(expected.split(";"));
    }

    @Test
    void shouldFindRegionAndCityStoredWithAccentsAndWithout() {
        save("Com acento", "Brasília", BrazilianState.DF, "Região Sul");
        save("Sem acento", "BRASILIA", BrazilianState.DF, "Regiao Sul");

        assertThat(names(list("SUPERVISOR", "?city=brasilia"))).containsExactly("Com acento", "Sem acento");
        assertThat(names(list("SUPERVISOR", "?region=REGIÃO SUL"))).containsExactly("Com acento", "Sem acento");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "?name=emporio                 | Empório Carioca",
        "?name=EMPÓRIO                 | Empório Carioca",
        "?name=ca                      | Atacado Santana;Empório Carioca;Mercado Paulista",
        "?name= santana                | Atacado Santana",
        "?name=merc&city=são paulo     | Mercado Paulista",
        "?name=fechada&active=false    | Loja Fechada",
        "?name=                        | Atacado Santana;Empório Carioca;Mercado Paulista"
    })
    void shouldSearchAnyPartOfNameIgnoringCaseAndAccents(String query, String expected) {
        assertThat(names(list("SUPERVISOR", query))).containsExactly(expected.split(";"));
    }

    @Test
    void shouldNotRevealInactiveStoreToPromoterWhenSearchingByName() {
        assertThat(names(list("PROMOTER", "?name=fechada&active=false"))).isEmpty();
    }

    @Test
    void shouldTreatWildcardsInNameAsText() {
        save("Loja 100%_Natural\\SP", "Santos", BrazilianState.SP, "Litoral");

        assertThat(names(search("100%_natural\\sp"))).containsExactly("Loja 100%_Natural\\SP");
        assertThat(names(search("%"))).containsExactly("Loja 100%_Natural\\SP");
        assertThat(names(search("merc_do"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"?city=São", "?city=sao", "?city=%", "?city=S_o Paulo", "?region=Zona", "?region=Sul"})
    void shouldReturnEmptyPageWhenCityOrRegionIsNotComplete(String query) {
        MvcTestResult result = list("SUPERVISOR", query);

        assertThat(result).hasStatusOk();
        assertThat(names(result)).isEmpty();
    }

    @Test
    void shouldPaginateAndSort() {
        MvcTestResult result = list("SUPERVISOR", "?sort=city,asc&sort=name,desc&size=2");

        assertThat(names(result)).containsExactly("Empório Carioca", "Mercado Paulista");
        assertThat(result).bodyJson().extractingPath("$.page.totalElements").isEqualTo(3);
        assertThat(result).bodyJson().extractingPath("$.page.totalPages").isEqualTo(2);
    }

    @Test
    void shouldNotRepeatOrSkipStoresWithSameNameAcrossPages() {
        for (int i = 0; i < 10; i++) {
            save("Rede Igual", "Campinas", BrazilianState.SP, "Interior");
        }
        List<String> ids = new ArrayList<>();
        for (int page = 0; page < 5; page++) {
            MvcTestResult result = list("SUPERVISOR", "?city=Campinas&size=2&page=" + page);
            ids.addAll(read(result, "$.content[*].id"));
        }

        assertThat(ids).hasSize(10).doesNotHaveDuplicates().isSorted();
    }

    @ParameterizedTest
    @CsvSource({"?sort=latitude, sort", "?city=a%00b, city", "?name=a%00b, name"})
    void shouldReturnBadRequestWhenSortOrFilterIsInvalid(String query, String field) {
        MvcTestResult result = mvc.get().uri(URI.create(STORES + query))
                .with(user("ana").roles("SUPERVISOR")).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }

    @Test
    void shouldReturnBadRequestInPortugueseWhenActiveIsNotBoolean() {
        assertThat(list("SUPERVISOR", "?active=talvez")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail")
                .isEqualTo("O valor 'talvez' é inválido para o parâmetro 'active'.");
    }

    // ---------------------------------------------------------------- GET por id

    @Test
    void shouldFollowLocationReturnedOnCreation() {
        MvcTestResult created = mvc.post().uri(STORES).with(user("ana").roles("SUPERVISOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Nova", "address": "Rua A, 1", "city": "Santos", "state": "SP", "region": "Litoral",
                         "latitude": -23.96, "longitude": -46.33}""")
                .exchange();
        String location = created.getResponse().getHeader(HttpHeaders.LOCATION);

        assertThat(mvc.get().uri(location).with(user("ana").roles("PROMOTER"))).hasStatusOk()
                .bodyJson().extractingPath("$.name").isEqualTo("Nova");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "SUPERVISOR"})
    void shouldReturnInactiveStoreToAllowedRoles(String role) {
        assertThat(get(role, inactive.getId())).hasStatusOk()
                .bodyJson().extractingPath("$.active").isEqualTo(false);
    }

    @Test
    void shouldHideInactiveStoreFromPromoterAsIfItDidNotExist() {
        MvcTestResult hidden = get("PROMOTER", inactive.getId());
        MvcTestResult missing = get("PROMOTER", UUID.randomUUID());

        assertThat(hidden).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Loja não encontrada.");
        assertThat(missing).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Loja não encontrada.");
    }

    @Test
    void shouldRequireToken() {
        assertThat(mvc.get().uri(STORES)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri(STORES + "/" + inactive.getId())).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private Store save(String name, String city, BrazilianState state, String region) {
        return storeRepository.saveAndFlush(Store.create(name, "Rua A, 1", city, state, region, -23.5, -46.6,
                Instant.parse("2026-12-19T15:00:00Z")));
    }

    private MvcTestResult list(String role, String query) {
        return mvc.get().uri(STORES + query).with(user("ana").roles(role)).exchange();
    }

    private MvcTestResult search(String name) {
        return mvc.get().uri(STORES).param("name", name).with(user("ana").roles("SUPERVISOR")).exchange();
    }

    private MvcTestResult get(String role, UUID id) {
        return mvc.get().uri(STORES + "/" + id).with(user("ana").roles(role)).exchange();
    }

    private static List<String> names(MvcTestResult result) {
        return read(result, "$.content[*].name");
    }

    private static List<String> read(MvcTestResult result, String path) {
        return JsonPath.read(new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8), path);
    }
}
