package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OpenApiConfigIT {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void shouldExposeOpenApiDocsWithApiInfoAndBearerJwtSchemeWithoutToken() {
        MvcTestResult result = mvc.get().uri("/v3/api-docs").exchange();

        assertThat(result).hasStatusOk().hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        assertThat(result).bodyJson().extractingPath("$.info.title").isEqualTo("Gestão de Visitas API");
        assertThat(result).bodyJson().extractingPath("$.info.version").isEqualTo("v1");
        assertThat(result).bodyJson().extractingPath("$.components.securitySchemes.bearerAuth.type")
                .isEqualTo("http");
        assertThat(result).bodyJson().extractingPath("$.components.securitySchemes.bearerAuth.scheme")
                .isEqualTo("bearer");
        assertThat(result).bodyJson().extractingPath("$.components.securitySchemes.bearerAuth.bearerFormat")
                .isEqualTo("JWT");
        assertThat(result).bodyJson().extractingPath("$.security[0].bearerAuth").asArray().isEmpty();
    }

    @Test
    void shouldRedirectSwaggerUiPathToUiIndexWithoutToken() {
        assertThat(mvc.get().uri("/swagger-ui.html"))
                .hasStatus3xxRedirection()
                .hasRedirectedUrl("/swagger-ui/index.html");
        assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatusOk();
    }
}
