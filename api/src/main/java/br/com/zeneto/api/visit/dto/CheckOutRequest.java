package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.shared.validation.CompleteCoordinates;
import br.com.zeneto.api.shared.validation.OptionalCoordinates;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;

@Schema(description = "Localização do promotor no check-out; opcional, guardada só para auditoria")
@CompleteCoordinates
public record CheckOutRequest(

        @Schema(description = "Latitude em graus decimais; enviar junto com a longitude", example = "-23.561414",
                minimum = "-90", maximum = "90", nullable = true)
        @DecimalMin("-90")
        @DecimalMax("90")
        Double latitude,

        @Schema(description = "Longitude em graus decimais; enviar junto com a latitude", example = "-46.655881",
                minimum = "-180", maximum = "180", nullable = true)
        @DecimalMin("-180")
        @DecimalMax("180")
        Double longitude,

        @Schema(description = "Precisão do GPS em metros", example = "12.5", minimum = "0",
                maximum = "100000", nullable = true)
        @DecimalMin("0")
        @DecimalMax("100000")
        Double accuracy) implements OptionalCoordinates {
}
