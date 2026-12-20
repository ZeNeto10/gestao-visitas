package br.com.zeneto.api.user.controller;

import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.shared.validation.SortableBy;
import br.com.zeneto.api.user.dto.PromoterDetailsResponse;
import br.com.zeneto.api.user.dto.PromoterResponse;
import br.com.zeneto.api.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/promoters")
@Tag(name = "Promotores", description = "Consulta de promotores para agendar e filtrar visitas (ADMIN e SUPERVISOR)")
public class PromoterController {

    static final String PROBLEM_JSON = "application/problem+json";

    private final UserService userService;

    public PromoterController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Lista promotores com paginação e busca por nome",
            description = "Somente ADMIN e SUPERVISOR. Traz só id e nome. Por padrão, somente os ativos. A busca "
                    + "encontra qualquer trecho do nome, sem diferenciar maiúsculas nem acentos. Ordenação por name. "
                    + "Padrão: 20 por página (máx. 100), por nome.")
    @ApiResponse(responseCode = "200", description = "Página de promotores")
    @ApiResponse(responseCode = "400", description = "Filtro, paginação ou ordenação inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"sort","message":"ordenação permitida somente por: [name]"}]}""")))
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PagedModel<PromoterResponse> list(
            @Parameter(description = "Trecho do nome", example = "souza")
            @RequestParam(required = false) @Size(max = 120) @NoControlCharacters String name,
            @Parameter(description = "false para listar somente os inativos")
            @RequestParam(defaultValue = "true") boolean active,
            @ParameterObject @SortableBy("name")
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC)
            Pageable pageable) {
        return new PagedModel<>(userService.findPromoters(name, active, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta um promotor pelo id",
            description = "Somente ADMIN e SUPERVISOR. Traz também os inativos. Um usuário que não é promotor "
                    + "responde 404.")
    @ApiResponse(responseCode = "200", description = "Promotor encontrado")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Promotor não encontrado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Promotor não encontrado."}""")))
    public PromoterDetailsResponse findById(@PathVariable UUID id) {
        return userService.findPromoterById(id);
    }
}
