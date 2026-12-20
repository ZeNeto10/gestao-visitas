package br.com.zeneto.api.store.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class CheckInSettingsControllerIT {

    private static final String SETTINGS = "/api/v1/settings/check-in";

    @Autowired
    private MockMvcTester mvc;

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN", "SUPERVISOR"})
    void shouldReturnDefaultRadiusAndLimits(String role) {
        assertThat(mvc.get().uri(SETTINGS).with(user("ana@example.com").roles(role)))
                .hasStatusOk().bodyJson().isStrictlyEqualTo("""
                        {"defaultRadiusMeters": 100, "minRadiusMeters": 50, "maxRadiusMeters": 1000}""");
    }

    @Test
    void shouldForbidPromoter() {
        assertThat(mvc.get().uri(SETTINGS).with(user("ana@example.com").roles("PROMOTER")))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.status").isEqualTo(403);
    }

    @Test
    void shouldRequireAuthentication() {
        assertThat(mvc.get().uri(SETTINGS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }
}
