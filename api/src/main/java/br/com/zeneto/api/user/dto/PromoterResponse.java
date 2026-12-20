package br.com.zeneto.api.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Promotor, só com o necessário para escolher um")
public record PromoterResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90")
        UUID id,

        @Schema(example = "Maria Souza")
        String name) {
}
