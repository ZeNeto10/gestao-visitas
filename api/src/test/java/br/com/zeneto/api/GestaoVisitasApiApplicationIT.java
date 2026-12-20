package br.com.zeneto.api;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.store.seed.DevStoreSeeder;
import br.com.zeneto.api.user.seed.DevUserSeeder;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class GestaoVisitasApiApplicationIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private Clock clock;

    @Autowired
    private ZoneId operationZoneId;

    @Test
    void shouldReportHealthUpWithDatabaseWhenCalledWithoutToken() {
        assertThat(mvc.get().uri("/actuator/health"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.status").isEqualTo("UP");
    }

    @Test
    void shouldExposeLivenessAndReadinessProbesWithoutToken() {
        assertThat(mvc.get().uri("/actuator/health/liveness")).hasStatusOk();
        assertThat(mvc.get().uri("/actuator/health/readiness")).hasStatusOk();
    }

    @Test
    void shouldReturnUnauthorizedWhenProtectedEndpointIsCalledWithoutToken() {
        assertThat(mvc.get().uri("/api/v1/stores")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/actuator/info")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldNotLoadDevSeedOutsideDevProfile(@Autowired ObjectProvider<DevUserSeeder> userSeeder,
            @Autowired ObjectProvider<DevStoreSeeder> storeSeeder) {
        assertThat(userSeeder.getIfAvailable()).isNull();
        assertThat(storeSeeder.getIfAvailable()).isNull();
    }

    @Test
    void shouldProvideUtcClockAndDefaultOperationZone() {
        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(operationZoneId).isEqualTo(ZoneId.of("America/Sao_Paulo"));
    }
}
