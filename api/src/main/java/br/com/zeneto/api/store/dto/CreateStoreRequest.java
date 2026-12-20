package br.com.zeneto.api.store.dto;

import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Dados para cadastro de loja")
public record CreateStoreRequest(

        @Schema(description = "Nome da loja", example = "Mercado Paulista", maxLength = 120)
        @NotBlank
        @Size(max = 120)
        @NoControlCharacters
        String name,

        @Schema(description = "Endereço", example = "Avenida Paulista, 1578", maxLength = 200)
        @NotBlank
        @Size(max = 200)
        @NoControlCharacters
        String address,

        @Schema(description = "Cidade", example = "São Paulo", maxLength = 100)
        @NotBlank
        @Size(max = 100)
        @NoControlCharacters
        String city,

        @Schema(description = "Sigla da UF", example = "SP")
        @NotNull
        BrazilianState state,

        @Schema(description = "Região de atendimento, definida pela operação", example = "Centro", maxLength = 60)
        @NotBlank
        @Size(max = 60)
        @NoControlCharacters
        String region,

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

        @Schema(description = "Raio de check-in em metros, de 50 a 1000; ausente usa o padrão (100)", example = "200",
                nullable = true)
        @Min(Store.MIN_CHECK_IN_RADIUS_METERS)
        @Max(Store.MAX_CHECK_IN_RADIUS_METERS)
        Integer checkInRadiusMeters) {
}
