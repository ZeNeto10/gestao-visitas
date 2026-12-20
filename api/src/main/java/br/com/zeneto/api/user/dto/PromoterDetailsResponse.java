package br.com.zeneto.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Promotor consultado pelo id")
public record PromoterDetailsResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90")
        UUID id,

        @Schema(example = "Maria Souza")
        String name,

        @Schema(description = "Se o promotor está ativo", example = "true")
        boolean active) {
}
