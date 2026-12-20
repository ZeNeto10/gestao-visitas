package br.com.zeneto.api.user.controller;

import br.com.zeneto.api.shared.security.CurrentUserId;
import br.com.zeneto.api.shared.validation.SortableBy;
import br.com.zeneto.api.shared.web.DeactivationResponse;
import br.com.zeneto.api.user.dto.CreateUserRequest;
import br.com.zeneto.api.user.dto.ResetPasswordRequest;
import br.com.zeneto.api.user.dto.UpdateUserRequest;
import br.com.zeneto.api.user.dto.UpdatedUserResponse;
import br.com.zeneto.api.user.dto.UserResponse;
import br.com.zeneto.api.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Usuários", description = "Gestão de usuários e perfis de acesso (ADMIN)")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
        content = @Content(mediaType = UserController.PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
public class UserController {

    static final String PROBLEM_JSON = "application/problem+json";

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    @Operation(summary = "Cadastra um usuário", description = "O e-mail é normalizado para minúsculas e deve ser único.")
    @ApiResponse(responseCode = "201", description = "Usuário criado; header Location aponta para o recurso")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"email","message":"deve ser um endereço de e-mail bem formado"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como administrador."}""")))
    @ApiResponse(responseCode = "409", description = "E-mail já cadastrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Já existe um usuário cadastrado com este e-mail."}""")))
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request,
            @CurrentUserId UUID currentUserId) {
        UserResponse created = userService.create(request, currentUserId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lista usuários com paginação",
            description = "Parâmetros page (base 0), size (máx. 100) e sort (ex.: sort=name,asc), "
                    + "por name, email, role, active ou createdAt. Padrão: 20 por página, ordenado por nome.")
    @ApiResponse(responseCode = "200", description = "Página de usuários")
    @ApiResponse(responseCode = "400", description = "Parâmetro de paginação ou ordenação inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"sort",\
                            "message":"ordenação permitida somente por: [name, email, role, active, createdAt]"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PagedModel<UserResponse> list(
            @ParameterObject @SortableBy({"name", "email", "role", "active", "createdAt"})
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return new PagedModel<>(userService.findAll(pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta um usuário pelo id")
    @ApiResponse(responseCode = "200", description = "Usuário encontrado")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Usuário não encontrado."}""")))
    public UserResponse findById(@PathVariable UUID id) {
        return userService.findById(id);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Altera nome e perfil de um usuário",
            description = "Alteração parcial: campos ausentes ou nulos não são alterados. "
                    + "Um ADMIN não pode alterar o próprio perfil. Se um promotor mudar de perfil, as visitas "
                    + "SCHEDULED dele de hoje em diante são canceladas e contadas em canceledVisits.")
    @ApiResponse(responseCode = "200", description = "Usuário atualizado")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"role",\
                            "message":"valor inválido; valores aceitos: ADMIN, SUPERVISOR, PROMOTER"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como administrador."}""")))
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Usuário não encontrado."}""")))
    @ApiResponse(responseCode = "422", description = "Tentativa de alterar o próprio perfil",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Você não pode alterar o próprio perfil de acesso."}""")))
    public UpdatedUserResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request,
            @CurrentUserId UUID currentUserId) {
        return userService.update(id, request, currentUserId);
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Desativa um usuário",
            description = "Impede novos logins; um token já emitido vale até expirar. Cancela as visitas SCHEDULED do "
                    + "promotor de hoje em diante e informa quantas foram. Reativar não restaura essas visitas.")
    @ApiResponse(responseCode = "200", description = "Usuário inativo")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como administrador."}""")))
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Usuário não encontrado."}""")))
    @ApiResponse(responseCode = "422", description = "Tentativa de desativar o próprio usuário",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Você não pode desativar o próprio usuário."}""")))
    public DeactivationResponse deactivate(@PathVariable UUID id, @CurrentUserId UUID currentUserId) {
        return new DeactivationResponse(userService.deactivate(id, currentUserId));
    }

    @PatchMapping("/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reativa um usuário",
            description = "Sem efeito se já estiver ativo; não restaura visitas canceladas.")
    @ApiResponse(responseCode = "204", description = "Usuário ativo")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como administrador."}""")))
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Usuário não encontrado."}""")))
    @ApiResponse(responseCode = "422", description = "Tentativa de reativar o próprio usuário",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Você não pode reativar o próprio usuário."}""")))
    public void activate(@PathVariable UUID id, @CurrentUserId UUID currentUserId) {
        userService.activate(id, currentUserId);
    }

    @PatchMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Redefine a senha de outro usuário",
            description = "Para quem esqueceu a senha. Os tokens já emitidos continuam válidos até expirar. A própria "
                    + "senha é trocada em PATCH /api/v1/auth/password, que exige a atual.")
    @ApiResponse(responseCode = "204", description = "Senha redefinida")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"newPassword","message":"deve ter no mínimo 8 caracteres"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como administrador."}""")))
    @ApiResponse(responseCode = "404", description = "Usuário não encontrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Usuário não encontrado."}""")))
    @ApiResponse(responseCode = "422", description = "Tentativa de redefinir a própria senha",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Para trocar a própria senha, use PATCH /api/v1/auth/password e informe a senha \
                            atual."}""")))
    public void resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest request,
            @CurrentUserId UUID currentUserId) {
        userService.resetPassword(id, request, currentUserId);
    }
}
