package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.shared.validation.NullOrNotBlank;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Registro de visita não realizada")
public record MissVisitRequest(

        @Schema(description = "Motivo, opcional", example = "Promotor não compareceu", maxLength = 200,
                nullable = true)
        @NullOrNotBlank
        @Size(max = 200)
        @NoControlCharacters
        String reason) {
}
