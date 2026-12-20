package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.shared.validation.NoControlCharacters;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Cancelamento de visita")
public record CancelVisitRequest(

        @Schema(description = "Motivo do cancelamento", example = "Loja em reforma", maxLength = 200)
        @NotBlank
        @Size(max = 200)
        @NoControlCharacters
        String reason) {
}
