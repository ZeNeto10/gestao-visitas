package br.com.zeneto.api.user.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Contexto real com o perfil {@code prod}, configurado só pelas variáveis de ambiente documentadas. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("prod")
@Import(TestcontainersConfiguration.class)
class FirstAdminInitializerIT {

    private static final String EMAIL = "Primeira.Admin@example.com";
    private static final String PASSWORD = "S3nh@DoPrimeiroAdmin";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FirstAdminInitializer initializer;

    @DynamicPropertySource
    static void environment(DynamicPropertyRegistry registry) throws NoSuchAlgorithmException {
        byte[] key = KeyPairGenerator.getInstance("RSA").generateKeyPair().getPrivate().getEncoded();
        registry.add("JWT_PRIVATE_KEY", () -> "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(key) + "\n-----END PRIVATE KEY-----");
        registry.add("ADMIN_NAME", () -> "Primeira Admin");
        registry.add("ADMIN_EMAIL", () -> EMAIL);
        registry.add("ADMIN_PASSWORD", () -> PASSWORD);
        // Exigidas pelo perfil; a conexão de fato vem do Testcontainers
        registry.add("DB_URL", () -> "jdbc:postgresql://nao-usado/nao-usado");
        registry.add("DB_USERNAME", () -> "nao-usado");
        registry.add("DB_PASSWORD", () -> "nao-usado");
    }

    @BeforeEach
    void startWithEmptyDatabase() {
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldCreateAdminWhoCanLogin() {
        initializer.afterSingletonsInstantiated();

        assertThat(userRepository.findAll()).singleElement().satisfies(admin -> {
            assertThat(admin.getName()).isEqualTo("Primeira Admin");
            assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
            assertThat(admin.getPasswordHash()).startsWith("{bcrypt}");
        });
        assertThat(mvc.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(EMAIL, PASSWORD)))
                .hasStatus(HttpStatus.OK);
    }

    @Test
    void shouldNotCreateAnotherAdminNorChangeTheExistingOne() {
        userRepository.saveAndFlush(user("outra@example.com", Role.ADMIN));

        initializer.afterSingletonsInstantiated();

        assertThat(userRepository.findAll()).extracting(User::getEmail, User::getPasswordHash)
                .containsExactly(tuple("outra@example.com", "{bcrypt}hash"));
    }

    @Test
    void shouldNotPromoteExistingUserWithSameEmail() {
        userRepository.saveAndFlush(user(EMAIL, Role.PROMOTER));

        assertThatThrownBy(initializer::afterSingletonsInstantiated).hasMessage(FirstAdminInitializer.EMAIL_IN_USE);

        assertThat(userRepository.findAll()).extracting(User::getRole).containsExactly(Role.PROMOTER);
    }

    private static User user(String email, Role role) {
        return User.create("Ana", email, "{bcrypt}hash", role, Instant.parse("2026-12-19T15:00:00Z"));
    }
}
