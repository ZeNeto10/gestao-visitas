package br.com.zeneto.api.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class UserControllerIT {

    private static final String USERS = "/api/v1/users";
    private static final RequestPostProcessor ADMIN = user("admin@example.com").roles("ADMIN");
    private static final Instant CREATED_AT = Instant.parse("2026-12-09T15:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAllInBatch();
    }

    // ---------------------------------------------------------------- POST

    @Test
    void shouldCreateUserReturningLocationAndNeverExposingPassword() {
        MvcTestResult result = createUser("""
                {"name": "  Maria Souza ", "email": "Maria.Souza@Example.com",
                 "password": "S3nh@Forte", "role": "PROMOTER"}""");

        assertThat(result).hasStatus(HttpStatus.CREATED);
        String id = result.getResponse().getHeader(HttpHeaders.LOCATION).replaceAll(".*/", "");
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith(USERS + "/" + id);
        assertThat(UUID.fromString(id).version()).isEqualTo(7);
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id);
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Maria Souza");
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("maria.souza@example.com");
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("PROMOTER");
        assertThat(result).bodyJson().extractingPath("$.active").isEqualTo(true);
        assertThat(result).bodyJson().extractingPath("$.createdAt").isNotNull();
        assertThat(result).bodyText().doesNotContain("password").doesNotContain("S3nh@Forte");

        String storedHash = jdbcTemplate.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?", String.class, UUID.fromString(id));
        assertThat(storedHash).startsWith("{bcrypt}");
        assertThat(passwordEncoder.matches("S3nh@Forte", storedHash)).isTrue();
    }

    @Test
    void shouldReturnBadRequestWithPortugueseDefaultMessagesWhenFieldsAreInvalid() {
        MvcTestResult result = createUser("""
                {"name": "", "email": "invalido", "password": "curta", "role": null}""");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type")
                .isEqualTo("urn:gestao-visitas:problem:validation-error");
        assertFieldError(result, "name", "não deve estar em branco");
        assertFieldError(result, "email", "deve ser um endereço de e-mail bem formado");
        assertFieldError(result, "password", "deve ter no mínimo 8 caracteres");
        assertFieldError(result, "role", "não deve ser nulo");
    }

    @Test
    void shouldRejectNameWithNullByteInsteadOfReportingDuplicateEmail() {
        MvcTestResult result = createUser("""
                {"name": "An\\u0000a", "email": "ana@example.com", "password": "S3nh@Forte", "role": "PROMOTER"}""");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertFieldError(result, "name", "não deve conter caracteres de controle");
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"CHEFE\"", "0", "\"\""})
    void shouldListAcceptedValuesWhenRoleIsInvalid(String role) {
        MvcTestResult result = createUser("""
                {"name": "Ana", "email": "ana@example.com", "password": "S3nh@Forte", "role": %s}""".formatted(role));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertFieldError(result, "role", "valor inválido; valores aceitos: ADMIN, SUPERVISOR, PROMOTER");
    }

    @Test
    void shouldRejectPasswordLongerThan72BytesWhenItHasMultiByteCharacters() {
        // 40 caracteres, 80 bytes em UTF-8: passaria em @Size(max = 72), mas o BCrypt rejeitaria
        MvcTestResult result = createUser("""
                {"name": "Maria", "email": "maria@example.com", "password": "%s", "role": "PROMOTER"}"""
                .formatted("ç".repeat(40)));

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertFieldError(result, "password",
                "deve ter no máximo 72 bytes (caracteres acentuados ocupam mais de um byte)");
    }

    @Test
    void shouldReturnConflictWhenEmailIsAlreadyRegisteredIgnoringCase() {
        saveUser("Maria", "maria@example.com", Role.PROMOTER);

        MvcTestResult result = createUser("""
                {"name": "Outra Maria", "email": "MARIA@example.com", "password": "S3nh@Forte", "role": "PROMOTER"}""");

        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("Já existe um usuário cadastrado com este e-mail.");
    }

    // ---------------------------------------------------------------- GET lista

    @Test
    void shouldListUsersPagedAndSortedByNameByDefault() {
        saveUser("Carla", "carla@example.com", Role.PROMOTER);
        saveUser("Ana", "ana@example.com", Role.ADMIN);
        saveUser("Bruno", "bruno@example.com", Role.SUPERVISOR);

        MvcTestResult result = mvc.get().uri(USERS).param("size", "2").with(ADMIN).exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.content[*].name").asArray()
                .containsExactly("Ana", "Bruno");
        assertThat(result).bodyJson().extractingPath("$.page.size").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$.page.number").isEqualTo(0);
        assertThat(result).bodyJson().extractingPath("$.page.totalElements").isEqualTo(3);
        assertThat(result).bodyJson().extractingPath("$.page.totalPages").isEqualTo(2);
    }

    @Test
    void shouldSortUsersByRequestedPropertyAndDirection() {
        saveUser("Ana", "ana@example.com", Role.ADMIN);
        saveUser("Bruno", "bruno@example.com", Role.SUPERVISOR);

        MvcTestResult result = mvc.get().uri(USERS).param("sort", "name,desc").with(ADMIN).exchange();

        assertThat(result).bodyJson().extractingPath("$.content[*].name").asArray()
                .containsExactly("Bruno", "Ana");
    }

    @Test
    void shouldNotRepeatOrSkipUsersWithSameRoleAcrossPages() {
        for (int i = 0; i < 10; i++) {
            saveUser("Pessoa " + i, "pessoa" + i + "@example.com", Role.PROMOTER);
        }
        List<String> ids = new ArrayList<>();
        for (int page = 0; page < 5; page++) {
            MvcTestResult result = mvc.get().uri(USERS).param("sort", "role").param("size", "2")
                    .param("page", String.valueOf(page)).with(ADMIN).exchange();
            ids.addAll(JsonPath.read(new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8),
                    "$.content[*].id"));
        }

        assertThat(ids).hasSize(10).doesNotHaveDuplicates().isSorted();
    }

    @Test
    void shouldCapPageSizeAtOneHundred() {
        MvcTestResult result = mvc.get().uri(USERS).param("size", "500").with(ADMIN).exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.page.size").isEqualTo(100);
    }

    @ParameterizedTest
    @ValueSource(strings = {"passwordHash", "foo", "name,passwordHash"})
    void shouldRejectSortByPropertyOutsideAllowedList(String sort) {
        MvcTestResult result = mvc.get().uri(USERS).param("sort", sort).with(ADMIN).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertFieldError(result, "sort",
                "ordenação permitida somente por: [name, email, role, active, createdAt]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"name", "email", "role", "active", "createdAt"})
    void shouldAcceptSortByEveryAllowedProperty(String sort) {
        assertThat(mvc.get().uri(USERS).param("sort", sort).with(ADMIN)).hasStatusOk();
    }

    // ---------------------------------------------------------------- GET por id

    @Test
    void shouldReturnUserWhenIdExists() {
        User saved = saveUser("Ana", "ana@example.com", Role.SUPERVISOR);

        MvcTestResult result = mvc.get().uri(USERS + "/{id}", saved.getId()).with(ADMIN).exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("ana@example.com");
        assertThat(result).bodyJson().extractingPath("$.createdAt").isEqualTo("2026-12-09T15:00:00Z");
    }

    @Test
    void shouldReturnNotFoundWhenUserDoesNotExist() {
        MvcTestResult result = mvc.get().uri(USERS + "/{id}", UUID.randomUUID()).with(ADMIN).exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Usuário não encontrado.");
    }

    @Test
    void shouldReturnBadRequestInPortugueseWhenIdIsNotAValidUuid() {
        MvcTestResult result = mvc.get().uri(USERS + "/abc").with(ADMIN).exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Parâmetro inválido");
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("O valor 'abc' é inválido para o parâmetro 'id'.");
    }

    // ---------------------------------------------------------------- autenticação

    @Test
    void shouldReturnUnauthorizedWhenRequestHasNoCredentials() {
        assertThat(mvc.get().uri(USERS)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // ---------------------------------------------------------------- apoio

    private MvcTestResult createUser(String json) {
        User admin = saveUser("Alice", "alice@example.com", Role.ADMIN);
        return mvc.post().uri(USERS)
                .with(jwt().jwt(token -> token.subject(admin.getId().toString()))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private User saveUser(String name, String email, Role role) {
        return userRepository.saveAndFlush(User.create(name, email, "{bcrypt}hash", role, CREATED_AT));
    }

    private static void assertFieldError(MvcTestResult result, String field, String message) {
        assertThat(result).bodyJson()
                .extractingPath("$.errors[?(@.field == '%s')].message".formatted(field))
                .asArray()
                .containsExactly(message);
    }
}
