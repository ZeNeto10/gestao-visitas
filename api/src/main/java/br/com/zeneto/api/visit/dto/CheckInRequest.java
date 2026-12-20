package br.com.zeneto.api.visit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Localização do promotor no check-in")
public record CheckInRequest(

        @Schema(description = "Latitude em graus decimais", example = "-23.561414", minimum = "-90", maximum = "90")
        @NotNull
        @DecimalMin("-90")
        @DecimalMax("90")
        Double latitude,

        @Schema(description = "Longitude em graus decimais", example = "-46.655881", minimum = "-180",
                maximum = "180")
        @NotNull
        @DecimalMin("-180")
        @DecimalMax("180")
        Double longitude,

        @Schema(description = "Precisão do GPS em metros; opcional, guardada só para auditoria", example = "12.5",
                minimum = "0", maximum = "100000", nullable = true)
        @DecimalMin("0")
        @DecimalMax("100000")
        Double accuracy) {
}
