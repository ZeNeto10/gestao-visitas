package br.com.zeneto.api.store.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
import java.time.Instant;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Edição, desativação e reativação de lojas. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class StoreManagementIT {

    private static final String STORES = "/api/v1/stores/";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private UUID id;

    @BeforeEach
    void setUp() {
        storeRepository.deleteAllInBatch();
        id = storeRepository.saveAndFlush(Store.create("Mercado Paulista", "Rua A, 1", "São Paulo",
                BrazilianState.SP, "Centro", -23.5, -46.6, Instant.parse("2026-12-19T15:00:00Z"))).getId();
    }

    @Test
    void shouldUpdateOnlyProvidedFields() {
        MvcTestResult result = patch("SUPERVISOR", "", "{\"name\": \" Empório \", \"state\": \"RJ\", \"city\": null}");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Empório");
        assertThat(reload()).extracting(Store::getName, Store::getAddress, Store::getCity, Store::getState,
                        Store::getRegion, Store::getLatitude, Store::getLongitude, Store::isActive)
                .containsExactly("Empório", "Rua A, 1", "São Paulo", BrazilianState.RJ, "Centro", -23.5, -46.6, true);
    }

    @Test
    void shouldUpdateCoordinatesTogether() {
        assertThat(patch("SUPERVISOR", "", "{\"latitude\": -22.9, \"longitude\": 0}")).hasStatusOk();

        assertThat(reload()).extracting(Store::getLatitude, Store::getLongitude).containsExactly(-22.9, 0.0);
    }

    @Test
    void shouldUpdateOnlyCheckInRadius() {
        assertThat(patch("SUPERVISOR", "", "{\"checkInRadiusMeters\": 300}")).hasStatusOk()
                .bodyJson().extractingPath("$.checkInRadiusMeters").isEqualTo(300);
        assertThat(patch("SUPERVISOR", "", "{\"checkInRadiusMeters\": null}")).hasStatusOk();
        assertFieldError(patch("SUPERVISOR", "", "{\"checkInRadiusMeters\": 1001}"), "checkInRadiusMeters");

        assertThat(reload()).extracting(Store::getCheckInRadiusMeters, Store::getLatitude, Store::getName)
                .containsExactly(300, -23.5, "Mercado Paulista");
    }

    @Test
    void shouldReturnStoreToDefaultRadius() {
        assertThat(patch("SUPERVISOR", "", "{\"checkInRadiusMeters\": 300}")).hasStatusOk()
                .bodyJson().extractingPath("$.effectiveCheckInRadiusMeters").isEqualTo(300);

        MvcTestResult result = patch("SUPERVISOR", "",
                "{\"useDefaultCheckInRadius\": true, \"checkInRadiusMeters\": null}");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.checkInRadiusMeters").isNull();
        assertThat(result).bodyJson().extractingPath("$.effectiveCheckInRadiusMeters").isEqualTo(100);
        assertThat(reload()).extracting(Store::getCheckInRadiusMeters, Store::getName)
                .containsExactly(null, "Mercado Paulista");
        // Repetir o pedido não muda nada
        assertThat(patch("SUPERVISOR", "", "{\"useDefaultCheckInRadius\": true}")).hasStatusOk();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"useDefaultCheckInRadius\": false}", "{\"useDefaultCheckInRadius\": null}", "{}"})
    void shouldKeepOwnRadiusWhenDefaultIsNotRequested(String json) {
        assertThat(patch("SUPERVISOR", "", "{\"checkInRadiusMeters\": 300, \"useDefaultCheckInRadius\": false}"))
                .hasStatusOk();

        assertThat(patch("SUPERVISOR", "", json)).hasStatusOk();

        assertThat(reload().getCheckInRadiusMeters()).isEqualTo(300);
    }

    @Test
    void shouldRejectOwnAndDefaultRadiusTogether() {
        MvcTestResult result = patch("SUPERVISOR", "",
                "{\"name\": \"Empório\", \"checkInRadiusMeters\": 300, \"useDefaultCheckInRadius\": true}");

        assertFieldError(result, "useDefaultCheckInRadius");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("não pode ser verdadeiro junto com um raio em checkInRadiusMeters");
        assertThat(reload()).extracting(Store::getName, Store::getCheckInRadiusMeters)
                .containsExactly("Mercado Paulista", null);
    }

    @ParameterizedTest
    @CsvSource({"latitude, longitude", "longitude, latitude"})
    void shouldRejectSingleCoordinatePointingToTheMissingOne(String sent, String missing) {
        MvcTestResult result = patch("SUPERVISOR", "", "{\"%s\": 10}".formatted(sent));

        assertFieldError(result, missing);
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("latitude e longitude devem ser informadas juntas");
        assertThat(reload()).extracting(Store::getLatitude, Store::getLongitude).containsExactly(-23.5, -46.6);
    }

    @Test
    void shouldReturnBadRequestWhenUpdateIsInvalid() {
        assertFieldError(patch("SUPERVISOR", "", "{\"name\": \"  \"}"), "name");
        assertFieldError(patch("SUPERVISOR", "", "{\"region\": \"%s\"}".formatted("a".repeat(61))), "region");
        assertFieldError(patch("SUPERVISOR", "", "{\"latitude\": 91, \"longitude\": 0}"), "latitude");
        assertFieldError(patch("SUPERVISOR", "", "{\"state\": \"XX\"}"), "state");
    }

    @Test
    void shouldDeactivateAndActivateIdempotently() {
        assertThat(patch("SUPERVISOR", "/deactivate", "")).hasStatusOk()
                .bodyJson().isStrictlyEqualTo("{\"canceledVisits\": 0}");
        assertThat(patch("SUPERVISOR", "/deactivate", "")).hasStatusOk();
        assertThat(reload().isActive()).isFalse();
        assertThat(mvc.get().uri(STORES + id).with(user("ana").roles("PROMOTER"))).hasStatus(HttpStatus.NOT_FOUND);

        assertThat(patch("SUPERVISOR", "/activate", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(patch("SUPERVISOR", "/activate", "")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.get().uri(STORES + id).with(user("ana").roles("PROMOTER"))).hasStatusOk();
    }

    @Test
    void shouldNotUndoConcurrentDeactivationWhenEditing() {
        TransactionTemplate outer = new TransactionTemplate(transactionManager);
        TransactionTemplate concurrent = new TransactionTemplate(transactionManager);
        concurrent.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        outer.executeWithoutResult(_ -> {
            Store loadedWhileActive = storeRepository.findById(id).orElseThrow();
            concurrent.executeWithoutResult(_ -> storeRepository.findById(id).orElseThrow().deactivate());
            loadedWhileActive.relocate(-22.9, -43.1);
        });

        assertThat(reload()).extracting(Store::getLatitude, Store::isActive).containsExactly(-22.9, false);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/deactivate", "/activate"})
    void shouldReturnNotFoundWhenStoreDoesNotExist(String path) {
        id = UUID.randomUUID();

        assertThat(patch("SUPERVISOR", path, "{}")).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson().extractingPath("$.detail").isEqualTo("Loja não encontrada.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/deactivate", "/activate"})
    void shouldAllowOnlySupervisor(String path) {
        assertThat(patch("ADMIN", path, "{}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(patch("PROMOTER", path, "{}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri(STORES + id + path)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.delete().uri(STORES + id).with(user("ana").roles("SUPERVISOR")))
                .hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
    }

    private Store reload() {
        return storeRepository.findById(id).orElseThrow();
    }

    private MvcTestResult patch(String role, String path, String json) {
        return mvc.patch().uri(STORES + id + path).with(user("ana").roles(role))
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private static void assertFieldError(MvcTestResult result, String field) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }
}
