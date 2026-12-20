package br.com.zeneto.api.store.controller;

import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.shared.validation.SortableBy;
import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreFilter;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.dto.UpdateStoreRequest;
import br.com.zeneto.api.store.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.Set;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/stores")
@Tag(name = "Lojas", description = "Gestão de lojas (SUPERVISOR); consulta para todos os perfis")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
        content = @Content(mediaType = StoreController.PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
public class StoreController {

    static final String PROBLEM_JSON = "application/problem+json";

    private static final Set<String> ROLES_THAT_VIEW_INACTIVE = Set.of("ROLE_ADMIN", "ROLE_SUPERVISOR");

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @PostMapping
    @Operation(summary = "Cadastra uma loja", description = "Somente SUPERVISOR. A loja é criada ativa.")
    @ApiResponse(responseCode = "201", description = "Loja criada; header Location aponta para o recurso")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {"type":"urn:gestao-visitas:problem:validation-error","title":"Dados inválidos",\
                            "status":400,"detail":"Um ou mais campos são inválidos.","instance":"/api/v1/stores",\
                            "timestamp":"2026-12-19T15:00:00Z",\
                            "errors":[{"field":"latitude","message":"deve ser menor que ou igual a 90"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {"type":"urn:gestao-visitas:problem:access-denied","title":"Acesso negado","status":403,\
                            "detail":"Você não tem permissão para acessar este recurso.","instance":"/api/v1/stores",\
                            "timestamp":"2026-12-19T15:00:00Z"}""")))
    public ResponseEntity<StoreResponse> create(@Valid @RequestBody CreateStoreRequest request) {
        StoreResponse created = storeService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lista lojas com paginação e filtros",
            description = "Por padrão, somente lojas ativas. Filtros opcionais e combináveis; cidade e região "
                    + "exigem o nome completo, ignoram maiúsculas e consideram acentos. Para PROMOTER, o filtro "
                    + "active é ignorado: ele vê apenas lojas ativas. Ordenação por name, city, state, region ou "
                    + "createdAt. Padrão: 20 por página (máx. 100), por nome.")
    @ApiResponse(responseCode = "200", description = "Página de lojas")
    @ApiResponse(responseCode = "400", description = "Filtro, paginação ou ordenação inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PagedModel<StoreResponse> list(
            @Parameter(description = "Nome completo da cidade", example = "São Paulo")
            @RequestParam(required = false) @Size(max = 100) @NoControlCharacters String city,
            @Parameter(description = "Nome completo da região", example = "Centro")
            @RequestParam(required = false) @Size(max = 60) @NoControlCharacters String region,
            @Parameter(description = "false para listar somente as inativas")
            @RequestParam(required = false) Boolean active,
            @ParameterObject @SortableBy({"name", "city", "state", "region", "createdAt"})
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC)
            Pageable pageable,
            @Parameter(hidden = true) Authentication authentication) {
        return new PagedModel<>(storeService.findAll(
                new StoreFilter(city, region, active), canViewInactive(authentication), pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta uma loja pelo id", description = "Para PROMOTER, uma loja inativa responde 404.")
    @ApiResponse(responseCode = "200", description = "Loja encontrada")
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {"type":"urn:gestao-visitas:problem:resource-not-found","title":"Recurso não encontrado",\
                            "status":404,"detail":"Loja não encontrada.",\
                            "instance":"/api/v1/stores/019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90",\
                            "timestamp":"2026-12-19T15:00:00Z"}""")))
    public StoreResponse findById(@PathVariable UUID id, @Parameter(hidden = true) Authentication authentication) {
        return storeService.findById(id, canViewInactive(authentication));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Altera os dados de uma loja",
            description = "Somente SUPERVISOR. Alteração parcial: campos ausentes ou nulos não são alterados. "
                    + "Latitude e longitude devem ser enviadas juntas.")
    @ApiResponse(responseCode = "200", description = "Loja atualizada")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject(value = """
                            {"type":"urn:gestao-visitas:problem:validation-error","title":"Dados inválidos",\
                            "status":400,"detail":"Um ou mais campos são inválidos.",\
                            "instance":"/api/v1/stores/019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90",\
                            "timestamp":"2026-12-19T15:00:00Z","errors":[{"field":"longitude",\
                            "message":"latitude e longitude devem ser informadas juntas"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public StoreResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateStoreRequest request) {
        return storeService.update(id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Desativa uma loja", description = "Somente SUPERVISOR. Sem efeito se já estiver inativa.")
    @ApiResponse(responseCode = "204", description = "Loja inativa")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public void deactivate(@PathVariable UUID id) {
        storeService.deactivate(id);
    }

    @PatchMapping("/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reativa uma loja", description = "Somente SUPERVISOR. Sem efeito se já estiver ativa.")
    @ApiResponse(responseCode = "204", description = "Loja ativa")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public void activate(@PathVariable UUID id) {
        storeService.activate(id);
    }

    /** Lista de quem pode, e não de quem não pode: um perfil novo nasce sem acesso às inativas. */
    private static boolean canViewInactive(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(ROLES_THAT_VIEW_INACTIVE::contains);
    }
}
