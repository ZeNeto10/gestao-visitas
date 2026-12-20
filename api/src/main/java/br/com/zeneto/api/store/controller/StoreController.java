package br.com.zeneto.api.store.controller;

import br.com.zeneto.api.shared.security.Roles;
import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.shared.validation.SortableBy;
import br.com.zeneto.api.shared.web.DeactivationResponse;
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

    private final StoreService storeService;

    public StoreController(StoreService storeService) {
        this.storeService = storeService;
    }

    @PostMapping
    @Operation(summary = "Cadastra uma loja", description = "Somente SUPERVISOR. A loja é criada ativa.")
    @ApiResponse(responseCode = "201", description = "Loja criada; header Location aponta para o recurso")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"latitude","message":"deve ser menor que ou igual a 90"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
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
            description = "Por padrão, somente lojas ativas. Filtros opcionais e combináveis. O nome busca "
                    + "qualquer trecho, sem diferenciar maiúsculas nem acentos; cidade e região exigem o nome "
                    + "completo, ignoram maiúsculas e consideram acentos. Para PROMOTER, o filtro active é ignorado: ele vê apenas lojas ativas. Ordenação por name, city, state, region ou "
                    + "createdAt. Padrão: 20 por página (máx. 100), por nome.")
    @ApiResponse(responseCode = "200", description = "Página de lojas")
    @ApiResponse(responseCode = "400", description = "Filtro, paginação ou ordenação inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"sort",\
                            "message":"ordenação permitida somente por: [name, city, state, region, createdAt]"}]}""")))
    public PagedModel<StoreResponse> list(
            @Parameter(description = "Trecho do nome", example = "mercado")
            @RequestParam(required = false) @Size(max = 120) @NoControlCharacters String name,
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
                new StoreFilter(name, city, region, active), canViewInactive(authentication), pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta uma loja pelo id", description = "Para PROMOTER, uma loja inativa responde 404.")
    @ApiResponse(responseCode = "200", description = "Loja encontrada")
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Loja não encontrada."}""")))
    public StoreResponse findById(@PathVariable UUID id, @Parameter(hidden = true) Authentication authentication) {
        return storeService.findById(id, canViewInactive(authentication));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Altera os dados de uma loja",
            description = "Somente SUPERVISOR. Alteração parcial: campos ausentes ou nulos não são alterados. "
                    + "Latitude e longitude devem ser enviadas juntas. Para a loja voltar ao raio de check-in padrão, "
                    + "envie useDefaultCheckInRadius como true, sem checkInRadiusMeters.")
    @ApiResponse(responseCode = "200", description = "Loja atualizada")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"longitude",\
                            "message":"latitude e longitude devem ser informadas juntas"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Loja não encontrada."}""")))
    public StoreResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateStoreRequest request) {
        return storeService.update(id, request);
    }

    @PatchMapping("/{id}/deactivate")
    @Operation(summary = "Desativa uma loja",
            description = "Somente SUPERVISOR. Cancela as visitas SCHEDULED de hoje em diante e informa quantas foram. "
                    + "Reativar a loja não restaura essas visitas.")
    @ApiResponse(responseCode = "200", description = "Loja inativa")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Loja não encontrada."}""")))
    public DeactivationResponse deactivate(@PathVariable UUID id) {
        return new DeactivationResponse(storeService.deactivate(id));
    }

    @PatchMapping("/{id}/activate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Reativa uma loja",
            description = "Somente SUPERVISOR. Sem efeito se já estiver ativa; não restaura visitas canceladas.")
    @ApiResponse(responseCode = "204", description = "Loja ativa")
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Loja não encontrada."}""")))
    public void activate(@PathVariable UUID id) {
        storeService.activate(id);
    }

    private static boolean canViewInactive(Authentication authentication) {
        return Roles.hasAny(authentication, "ADMIN", "SUPERVISOR");
    }
}
