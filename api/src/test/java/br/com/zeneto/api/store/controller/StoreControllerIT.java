package br.com.zeneto.api.store.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.repository.StoreRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class StoreControllerIT {

    private static final String STORES = "/api/v1/stores";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private StoreRepository storeRepository;

    @BeforeEach
    void cleanUp() {
        storeRepository.deleteAllInBatch();
    }

    @Test
    void shouldCreateActiveStoreReturningLocation() {
        MvcTestResult result = create("SUPERVISOR", json("\"SP\"", "-23.561414", "-46.655881"));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        Store saved = storeRepository.findAll().getFirst();
        assertThat(saved.getId().version()).isEqualTo(7);
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith(STORES + "/" + saved.getId());
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(saved.getId().toString());
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Mercado Paulista");
        assertThat(result).bodyJson().extractingPath("$.state").isEqualTo("SP");
        assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(true);
        assertThat(saved).extracting(Store::getCity, Store::getState, Store::getLatitude, Store::getLongitude)
                .containsExactly("São Paulo", BrazilianState.SP, -23.561414, -46.655881);
    }

    @ParameterizedTest
    @CsvSource({"90, 180", "-90, -180", "0, 0"})
    void shouldAcceptCoordinatesAtTheLimits(String latitude, String longitude) {
        assertThat(create("SUPERVISOR", json("\"SP\"", latitude, longitude))).hasStatus(HttpStatus.CREATED);
    }

    @ParameterizedTest
    @CsvSource({
        "90.000001, 0, latitude, deve ser menor que ou igual a 90",
        "-90.000001, 0, latitude, deve ser maior que ou igual a -90",
        "0, 180.000001, longitude, deve ser menor que ou igual a 180",
        "0, -180.000001, longitude, deve ser maior que ou igual a -180",
        "null, 0, latitude, não deve ser nulo",
        "0, null, longitude, não deve ser nulo"
    })
    void shouldReturnBadRequestWhenCoordinateIsInvalid(String latitude, String longitude, String field,
            String message) {
        MvcTestResult result = create("SUPERVISOR", json("\"SP\"", latitude, longitude));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo(message);
        assertThat(storeRepository.count()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"50", "1000", "null"})
    void shouldAcceptCheckInRadiusWithinLimitsOrAbsent(String radius) {
        MvcTestResult result = create("SUPERVISOR", jsonWithRadius(radius));

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.checkInRadiusMeters")
                .isEqualTo("null".equals(radius) ? null : Integer.valueOf(radius));
        assertThat(result).bodyJson().extractingPath("$.effectiveCheckInRadiusMeters")
                .isEqualTo("null".equals(radius) ? 100 : Integer.valueOf(radius));
    }

    @ParameterizedTest
    @CsvSource({
        "49, deve ser maior que ou igual à 50",
        "1001, deve ser menor que ou igual à 1000",
        "-100, deve ser maior que ou igual à 50",
        "99999999999, valor com formato inválido",
        "perto, valor com formato inválido"
    })
    void shouldReturnBadRequestWhenCheckInRadiusIsInvalid(String radius, String message) {
        MvcTestResult result = create("SUPERVISOR", jsonWithRadius("\"" + radius + "\""));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("checkInRadiusMeters");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo(message);
    }

    @Test
    void shouldRejectNotANumberCoordinate() {
        assertThat(create("SUPERVISOR", json("\"SP\"", "\"NaN\"", "0"))).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"sp\"", "\"São Paulo\"", "\"XX\""})
    void shouldListAcceptedStatesWhenStateIsInvalid(String state) {
        MvcTestResult result = create("SUPERVISOR", json(state, "0", "0"));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("state");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").asString()
                .startsWith("valor inválido; valores aceitos: AC, AL,");
    }

    @Test
    void shouldReturnBadRequestListingAllMissingFields() {
        MvcTestResult result = create("SUPERVISOR", "{}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly("address", "city", "latitude", "longitude", "name", "region", "state");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "PROMOTER"})
    void shouldForbidCreationForOtherRoles(String role) {
        assertThat(create(role, json("\"SP\"", "0", "0"))).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(storeRepository.count()).isZero();
    }

    @Test
    void shouldReturnUnauthorizedWithoutToken() {
        assertThat(mvc.post().uri(STORES).contentType(MediaType.APPLICATION_JSON)
                .content(json("\"SP\"", "0", "0"))).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private MvcTestResult create(String role, String json) {
        return mvc.post().uri(STORES).with(user(UUID.randomUUID().toString()).roles(role))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private static String jsonWithRadius(String radius) {
        return json("\"SP\"", "0", "0").replace("}", ", \"checkInRadiusMeters\": " + radius + "}");
    }

    private static String json(String state, String latitude, String longitude) {
        return """
                {"name": " Mercado Paulista ", "address": "Avenida Paulista, 1578", "city": "São Paulo",
                 "state": %s, "region": "Centro", "latitude": %s, "longitude": %s}"""
                .formatted(state, latitude, longitude);
    }
}
