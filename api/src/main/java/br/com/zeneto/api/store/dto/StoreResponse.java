package br.com.zeneto.api.store.dto;

import br.com.zeneto.api.store.domain.BrazilianState;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Loja cadastrada")
public record StoreResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90")
        UUID id,

        @Schema(example = "Mercado Paulista")
        String name,

        @Schema(example = "Avenida Paulista, 1578")
        String address,

        @Schema(example = "São Paulo")
        String city,

        @Schema(example = "SP")
        BrazilianState state,

        @Schema(example = "Centro")
        String region,

        @Schema(example = "-23.561414")
        double latitude,

        @Schema(example = "-46.655881")
        double longitude,

        @Schema(description = "Raio próprio da loja, em metros; nulo se ela usa o padrão", example = "200",
                nullable = true)
        Integer checkInRadiusMeters,

        @Schema(description = "Raio que vale no check-in, em metros: o próprio da loja ou, sem ele, o padrão",
                example = "200")
        int effectiveCheckInRadiusMeters,

        @Schema(example = "true")
        boolean active,

        @Schema(description = "Data de criação em UTC (ISO-8601)", example = "2026-12-19T15:00:00Z")
        Instant createdAt) {
}
