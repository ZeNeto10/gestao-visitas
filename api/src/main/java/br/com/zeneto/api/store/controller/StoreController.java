package br.com.zeneto.api.store.controller;

import br.com.zeneto.api.store.dto.CreateStoreRequest;
import br.com.zeneto.api.store.dto.StoreResponse;
import br.com.zeneto.api.store.service.StoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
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
}
