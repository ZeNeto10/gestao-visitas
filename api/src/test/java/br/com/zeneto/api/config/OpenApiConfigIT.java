package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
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
    void shouldExposeOpenApiDocsWithApiInfoAndBearerJwtScheme() {
        MvcTestResult result = mvc.get().uri("/v3/api-docs").with(user("ana@example.com")).exchange();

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
    void shouldRedirectSwaggerUiPathToUiIndex() {
        assertThat(mvc.get().uri("/swagger-ui.html").with(user("ana@example.com")))
                .hasStatus3xxRedirection()
                .hasRedirectedUrl("/swagger-ui/index.html");
        assertThat(mvc.get().uri("/swagger-ui/index.html").with(user("ana@example.com"))).hasStatusOk();
    }

    @Test
    void shouldRequireTokenForSwaggerOutsideDev() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldDocumentLoginAsPublicAndUsersAsProtected() {
        MvcTestResult result = mvc.get().uri("/v3/api-docs").with(user("ana@example.com")).exchange();

        assertThat(result).bodyJson().extractingPath("$.paths['/api/v1/auth/login'].post.security").asArray()
                .isEmpty();
        assertThat(result).bodyJson().extractingPath("$.paths['/api/v1/users'].get.responses").asMap()
                .containsKeys("200", "400", "401", "403");
        // O id do usuário autenticado vem do token e não pode aparecer como parâmetro
        assertThat(result).bodyJson().extractingPath("$.paths['/api/v1/users/{id}/deactivate'].patch.parameters[*].name")
                .asArray().containsExactly("id");
        assertThat(result).bodyJson().extractingPath("$.paths['/api/v1/stores'].get.parameters[*].name").asArray()
                .containsExactlyInAnyOrder("name", "city", "region", "active", "page", "size", "sort");
        assertThat(result).bodyJson().extractingPath("$.paths['/api/v1/visits'].get.parameters[*].name").asArray()
                .containsExactlyInAnyOrder("from", "to", "promoterId", "storeId", "status", "page", "size", "sort");
    }
}
