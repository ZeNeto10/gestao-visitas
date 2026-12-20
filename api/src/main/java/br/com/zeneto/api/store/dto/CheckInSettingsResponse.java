package br.com.zeneto.api.store.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Configurações de check-in, em metros")
public record CheckInSettingsResponse(

        @Schema(description = "Raio das lojas sem raio próprio", example = "100")
        int defaultRadiusMeters,

        @Schema(description = "Menor raio que uma loja pode ter", example = "50")
        int minRadiusMeters,

        @Schema(description = "Maior raio que uma loja pode ter", example = "1000")
        int maxRadiusMeters) {
}
