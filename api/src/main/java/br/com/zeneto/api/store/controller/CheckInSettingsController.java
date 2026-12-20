package br.com.zeneto.api.store.controller;

import br.com.zeneto.api.config.CheckInProperties;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.dto.CheckInSettingsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings/check-in")
@Tag(name = "Configurações", description = "Consulta das configurações da API (ADMIN e SUPERVISOR)")
public class CheckInSettingsController {

    private static final String PROBLEM_JSON = "application/problem+json";

    private final CheckInSettingsResponse settings;

    public CheckInSettingsController(CheckInProperties checkInProperties) {
        this.settings = new CheckInSettingsResponse(checkInProperties.defaultRadiusMeters(),
                Store.MIN_CHECK_IN_RADIUS_METERS, Store.MAX_CHECK_IN_RADIUS_METERS);
    }

    @GetMapping
    @Operation(summary = "Consulta as configurações de check-in",
            description = "Somente ADMIN e SUPERVISOR. Traz o raio das lojas sem raio próprio e os limites aceitos em "
                    + "checkInRadiusMeters no cadastro e na edição de lojas.")
    @ApiResponse(responseCode = "200", description = "Configurações em vigor")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil ADMIN ou SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public CheckInSettingsResponse find() {
        return settings;
    }
}
