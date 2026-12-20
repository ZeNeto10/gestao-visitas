package br.com.zeneto.api.user.controller;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.DatabaseLocks;
import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.auth.service.TokenService;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** Edição, desativação e reativação de usuários, com tokens reais. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class UserManagementIT {

    private static final String USERS = "/api/v1/users/";
    private static final String PASSWORD = "S3nh@Forte";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private User admin;
    private User promoter;

    @BeforeEach
    void setUp() {
        userRepository.deleteAllInBatch();
        admin = save("Alice", "alice@example.com", Role.ADMIN);
        promoter = save("Diego", "diego@example.com", Role.PROMOTER);
    }

    @Test
    void shouldUpdateNameAndRoleKeepingOtherFields() {
        MvcTestResult result = patch(admin, promoter.getId(), "{\"name\": \" Diego Dias \", \"role\": \"SUPERVISOR\"}");

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Diego Dias");
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("SUPERVISOR");
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("diego@example.com");
        assertThat(result).bodyJson().extractingPath("$.canceledVisits").isEqualTo(0);
        assertThat(reload(promoter)).extracting(User::getName, User::getRole, User::isActive)
                .containsExactly("Diego Dias", Role.SUPERVISOR, true);
    }

    @Test
    void shouldKeepFieldsThatAreAbsentOrNull() {
        assertThat(patch(admin, promoter.getId(), "{\"name\": \"Diego Dias\", \"role\": null}")).hasStatusOk();
        assertThat(patch(admin, promoter.getId(), "{}")).hasStatusOk();

        assertThat(reload(promoter)).extracting(User::getName, User::getRole)
                .containsExactly("Diego Dias", Role.PROMOTER);
    }

    @Test
    void shouldReturnBadRequestWhenUpdateIsInvalid() {
        assertFieldError(patch(admin, promoter.getId(), "{\"name\": \"  \"}"), "name");
        assertFieldError(patch(admin, promoter.getId(), "{\"name\": \"%s\"}".formatted("a".repeat(121))), "name");
        assertFieldError(patch(admin, promoter.getId(), "{\"role\": \"CHEFE\"}"), "role");
    }

    @Test
    void shouldRejectAdminChangingOwnRoleButAllowRenamingSelf() {
        assertBusinessRule(patch(admin, admin.getId(), "{\"role\": \"PROMOTER\"}"),
                "Você não pode alterar o próprio perfil de acesso.");
        assertThat(patch(admin, admin.getId(), "{\"name\": \"Alice Andrade\"}")).hasStatusOk();

        assertThat(reload(admin)).extracting(User::getName, User::getRole)
                .containsExactly("Alice Andrade", Role.ADMIN);
    }

    @Test
    void shouldBlockLoginAfterDeactivationAndRestoreItAfterActivation() {
        assertThat(login(promoter)).hasStatusOk();

        assertThat(action(admin, promoter.getId(), "deactivate")).hasStatusOk()
                .bodyJson().isStrictlyEqualTo("{\"canceledVisits\": 0}");
        assertThat(login(promoter)).hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson().extractingPath("$.detail").isEqualTo("E-mail ou senha inválidos.");

        assertThat(action(admin, promoter.getId(), "activate")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(login(promoter)).hasStatusOk();
    }

    @Test
    void shouldBeIdempotentWhenDeactivatingInactiveUser() {
        action(admin, promoter.getId(), "deactivate");

        assertThat(action(admin, promoter.getId(), "deactivate")).hasStatusOk();
        assertThat(reload(promoter).isActive()).isFalse();
    }

    @Test
    void shouldRejectAdminDeactivatingSelf() {
        assertBusinessRule(action(admin, admin.getId(), "deactivate"),
                "Você não pode desativar o próprio usuário.");
        assertThat(reload(admin).isActive()).isTrue();
    }

    @Test
    void shouldOnlyAllowReadingWithTokenIssuedBeforeDeactivation(CapturedOutput output) {
        User otherAdmin = save("Bia", "bia@example.com", Role.ADMIN);
        String issuedToken = tokenService.issue(otherAdmin).accessToken();
        action(admin, otherAdmin.getId(), "deactivate");

        // Trade-off aceito no ADR 0006: para leitura, o token vale até expirar
        assertThat(mvc.get().uri("/api/v1/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + issuedToken))
                .hasStatusOk();
        assertNotActiveAdmin(action(otherAdmin, otherAdmin.getId(), "activate"));
        assertNotActiveAdmin(action(otherAdmin, promoter.getId(), "deactivate"));
        assertNotActiveAdmin(patch(otherAdmin, promoter.getId(), "{\"role\": \"ADMIN\"}"));
        assertNotActiveAdmin(create(otherAdmin, "novo@example.com"));
        assertNotActiveAdmin(resetPassword(otherAdmin, promoter, "N0va@Senha"));
        assertThat(reload(otherAdmin).isActive()).isFalse();
        assertThat(reload(promoter)).extracting(User::getRole, User::isActive).containsExactly(Role.PROMOTER, true);
        assertThat(userRepository.existsByEmail("novo@example.com")).isFalse();
        assertThat(output).contains("Gestão de usuários recusada: ADMIN inativo");
    }

    @Test
    void shouldRejectAdminActivatingSelf() {
        assertBusinessRule(action(admin, admin.getId(), "activate"), "Você não pode reativar o próprio usuário.");
    }

    /** Dois ADMINs, os únicos ativos, tentam remover um ao outro ao mesmo tempo: só o primeiro consegue. */
    @ParameterizedTest
    @CsvSource({"true, deactivate", "true, demote", "false, deactivate", "false, demote"})
    void shouldAlwaysKeepOneActiveAdminWhenAdminsRemoveEachOther(boolean olderFirst, String removal) {
        User newer = save("Bia", "bia@example.com", Role.ADMIN);
        User winner = olderFirst ? admin : newer;
        User loser = olderFirst ? newer : admin;

        CompletableFuture<MvcTestResult> pending = transactionTemplate.execute(_ -> {
            assertThat(remove(winner, loser, removal)).hasStatusOk();
            CompletableFuture<MvcTestResult> request =
                    CompletableFuture.supplyAsync(() -> remove(loser, winner, removal));
            DatabaseLocks.awaitBlockedTransaction(jdbcTemplate);
            return request;
        });

        assertNotActiveAdmin(pending.orTimeout(10, TimeUnit.SECONDS).join());
        assertThat(userRepository.findAll()).filteredOn(user -> user.isActive() && user.getRole() == Role.ADMIN)
                .singleElement().extracting(User::getId).isEqualTo(winner.getId());
    }

    /** O único ADMIN ativo só poderia ser removido por ele mesmo. */
    @Test
    void shouldRejectRemovingTheLastActiveAdmin() {
        assertThat(remove(admin, admin, "deactivate")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(remove(admin, admin, "demote")).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT);

        assertThat(reload(admin)).extracting(User::getRole, User::isActive).containsExactly(Role.ADMIN, true);
    }

    @Test
    void shouldResetPasswordOfAnotherUserWithoutExposingIt(CapturedOutput output) {
        MvcTestResult result = resetPassword(admin, promoter, "N0va@Senha");

        assertThat(result).hasStatus(HttpStatus.NO_CONTENT).body().isEmpty();
        assertThat(login(promoter, PASSWORD)).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login(promoter, "N0va@Senha")).hasStatusOk();
        assertThat(output).contains("Senha redefinida")
                .doesNotContain("N0va@Senha", promoter.getEmail(), admin.getEmail());
    }

    @Test
    void shouldResetPasswordOfInactiveUserWithoutReactivatingIt() {
        action(admin, promoter.getId(), "deactivate");

        assertThat(resetPassword(admin, promoter, "N0va@Senha")).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(login(promoter, "N0va@Senha")).hasStatus(HttpStatus.UNAUTHORIZED);

        action(admin, promoter.getId(), "activate");
        assertThat(login(promoter, "N0va@Senha")).hasStatusOk();
    }

    @Test
    void shouldRejectAdminResettingOwnPassword() {
        assertBusinessRule(resetPassword(admin, admin, "N0va@Senha"),
                "Para trocar a própria senha, use PATCH /api/v1/auth/password e informe a senha atual.");
        assertThat(login(admin)).hasStatusOk();
    }

    @Test
    void shouldReturnBadRequestWhenNewPasswordIsInvalid() {
        assertFieldError(resetPassword(admin, promoter, "curta"), "newPassword");
        assertFieldError(resetPassword(admin, promoter, "ç".repeat(40)), "newPassword");
        assertFieldError(resetPassword(admin, promoter, " ".repeat(8)), "newPassword");
        assertThat(login(promoter)).hasStatusOk();
    }

    @Test
    void shouldReturnNotFoundWhenUserDoesNotExist() {
        assertThat(patch(admin, UUID.randomUUID(), "{\"name\": \"Ana\"}")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(action(admin, UUID.randomUUID(), "deactivate")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(action(admin, UUID.randomUUID(), "activate")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/deactivate", "/activate", "/password"})
    void shouldRequireAdminRoleAndToken(String path) {
        String uri = USERS + admin.getId() + path;

        assertThat(mvc.patch().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer(promoter))
                .contentType(MediaType.APPLICATION_JSON).content("{\"newPassword\": \"N0va@Senha\"}"))
                .hasStatus(HttpStatus.FORBIDDEN);
        assertThat(mvc.patch().uri(uri)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private User save(String name, String email, Role role) {
        return userRepository.saveAndFlush(
                User.create(name, email, passwordEncoder.encode(PASSWORD), role, Instant.now()));
    }

    private User reload(User user) {
        return userRepository.findById(user.getId()).orElseThrow();
    }

    private String bearer(User user) {
        return "Bearer " + tokenService.issue(user).accessToken();
    }

    private MvcTestResult patch(User actor, UUID id, String json) {
        return mvc.patch().uri(USERS + id).header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult action(User actor, UUID id, String action) {
        return mvc.patch().uri(USERS + id + "/" + action).header(HttpHeaders.AUTHORIZATION, bearer(actor)).exchange();
    }

    private MvcTestResult create(User actor, String email) {
        return mvc.post().uri("/api/v1/users").header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "Novo", "email": "%s", "password": "%s", "role": "ADMIN"}""".formatted(email, PASSWORD))
                .exchange();
    }

    private MvcTestResult remove(User actor, User target, String removal) {
        return "demote".equals(removal)
                ? patch(actor, target.getId(), "{\"role\": \"SUPERVISOR\"}")
                : action(actor, target.getId(), removal);
    }

    private MvcTestResult resetPassword(User actor, User target, String newPassword) {
        return mvc.patch().uri(USERS + target.getId() + "/password").header(HttpHeaders.AUTHORIZATION, bearer(actor))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"newPassword\": \"%s\"}".formatted(newPassword)).exchange();
    }

    private MvcTestResult login(User user) {
        return login(user, PASSWORD);
    }

    private MvcTestResult login(User user, String password) {
        return mvc.post().uri("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(user.getEmail(), password))
                .exchange();
    }

    private static void assertFieldError(MvcTestResult result, String field) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }

    private static void assertNotActiveAdmin(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.FORBIDDEN).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("Seu usuário não está mais ativo como administrador.");
    }

    private static void assertBusinessRule(MvcTestResult result, String detail) {
        assertThat(result).hasStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(detail);
    }
}
