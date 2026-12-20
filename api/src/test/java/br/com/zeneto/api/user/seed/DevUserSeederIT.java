package br.com.zeneto.api.user.seed;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** O seed já rodou na subida do contexto, como na aplicação real. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class DevUserSeederIT {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DevUserSeeder seeder;

    @Test
    void shouldCreateOneAdminTwoSupervisorsAndFivePromotersOnStartup() {
        Map<Role, Long> countByRole = userRepository.findAll().stream()
                .collect(Collectors.groupingBy(User::getRole, Collectors.counting()));

        assertThat(countByRole).isEqualTo(Map.of(Role.ADMIN, 1L, Role.SUPERVISOR, 2L, Role.PROMOTER, 5L));
    }

    @Test
    void shouldNotDuplicateOrChangeUsersWhenRunAgain() {
        Map<UUID, String> before = passwordHashById();

        seeder.run(new DefaultApplicationArguments());

        assertThat(passwordHashById()).hasSize(8).isEqualTo(before);
    }

    @Test
    void shouldRecreateOnlyMissingUsers() {
        Map<UUID, String> before = passwordHashById();
        User removed = userRepository.findByEmail("promoter5@example.com").orElseThrow();
        userRepository.delete(removed);

        seeder.run(new DefaultApplicationArguments());

        before.remove(removed.getId());
        assertThat(passwordHashById()).hasSize(8).containsAllEntriesOf(before);
    }

    @Test
    void shouldAllowAdminToLoginWithDocumentedCredentialsAndListUsers() throws Exception {
        MvcTestResult login = mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"admin@example.com\", \"password\": \"Dev@12345\"}")
                .exchange();
        assertThat(login).hasStatusOk();
        String token = JsonPath.read(login.getResponse().getContentAsString(), "$.accessToken");

        assertThat(mvc.get().uri("/api/v1/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatusOk()
                .bodyJson().extractingPath("$.page.totalElements").isEqualTo(8);
    }

    private Map<UUID, String> passwordHashById() {
        return userRepository.findAll().stream()
                .collect(Collectors.toMap(User::getId, User::getPasswordHash));
    }
}
