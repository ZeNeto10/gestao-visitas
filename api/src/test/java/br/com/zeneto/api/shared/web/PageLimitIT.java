package br.com.zeneto.api.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import br.com.zeneto.api.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Todas as listagens respondem 400, e não 500, para uma página além do que o banco consegue calcular. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PageLimitIT {

    @Autowired
    private MockMvcTester mvc;

    @ParameterizedTest
    @CsvSource({"/api/v1/users, ADMIN", "/api/v1/promoters, SUPERVISOR", "/api/v1/stores, SUPERVISOR",
            "/api/v1/visits, SUPERVISOR"})
    void shouldReturnBadRequestOnlyWhenPageIsBeyondTheLimit(String path, String role) {
        MvcTestResult beyond = list(path, role, "21474837");

        assertThat(beyond).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(beyond).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("page");
        assertThat(list(path, role, "2147483647")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(list(path, role, "21474836")).hasStatusOk();
    }

    private MvcTestResult list(String path, String role, String page) {
        return mvc.get().uri(path + "?size=100&page=" + page)
                .with(jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_" + role)))
                .exchange();
    }
}
