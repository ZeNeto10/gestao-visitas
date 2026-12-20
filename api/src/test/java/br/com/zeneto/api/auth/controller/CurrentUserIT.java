package br.com.zeneto.api.auth.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Dados do usuário logado, com tokens reais. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class CurrentUserIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAllInBatch();
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void shouldReturnOnlyBasicDataForEveryRole(Role role) {
        User user = save(role);

        assertThat(me(tokenOf(user))).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id": "%s", "name": "Maria", "email": "maria@example.com", "role": "%s"}"""
                .formatted(user.getId(), role));
    }

    @Test
    void shouldReturnCurrentDataEvenWhenTokenIsOutdated() {
        User user = save(Role.SUPERVISOR);
        String token = tokenOf(user);
        user.changeRole(Role.PROMOTER);
        user.rename("Maria Lima");
        userRepository.saveAndFlush(user);

        MvcTestResult result = me(token);

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("PROMOTER");
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Maria Lima");
    }

    @Test
    void shouldForbidUserDeactivatedOrRemovedAfterTokenWasIssued() {
        User user = save(Role.PROMOTER);
        String token = tokenOf(user);
        user.deactivate();
        userRepository.saveAndFlush(user);
        assertNotActive(me(token));

        userRepository.deleteAllInBatch();
        assertNotActive(me(token));
    }

    @Test
    void shouldRequireToken() {
        assertThat(mvc.get().uri("/api/v1/auth/me")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private User save(Role role) {
        return userRepository.saveAndFlush(User.create("Maria", "maria@example.com", "{bcrypt}hash", role,
                Instant.parse("2026-12-20T15:00:00Z")));
    }

    private String tokenOf(User user) {
        return tokenService.issue(user).accessToken();
    }

    private MvcTestResult me(String token) {
        return mvc.get().uri("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private static void assertNotActive(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Seu usuário não está mais ativo.");
    }
}
