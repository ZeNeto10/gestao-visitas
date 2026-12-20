package br.com.zeneto.api.store.dto;

import br.com.zeneto.api.shared.validation.CompleteCoordinates;
import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.shared.validation.NullOrNotBlank;
import br.com.zeneto.api.shared.validation.OptionalCoordinates;
import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.store.domain.Store;
import br.com.zeneto.api.store.validation.SingleCheckInRadius;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

@Schema(description = "Alteração parcial de loja: campos ausentes ou nulos não são alterados. "
        + "Latitude e longitude devem ser enviadas juntas.")
@CompleteCoordinates
@SingleCheckInRadius
public record UpdateStoreRequest(

        @Schema(description = "Nome da loja", example = "Mercado Paulista", maxLength = 120)
        @NullOrNotBlank
        @Size(max = 120)
        @NoControlCharacters
        String name,

        @Schema(description = "Endereço", example = "Avenida Paulista, 1578", maxLength = 200)
        @NullOrNotBlank
        @Size(max = 200)
        @NoControlCharacters
        String address,

        @Schema(description = "Cidade", example = "São Paulo", maxLength = 100)
        @NullOrNotBlank
        @Size(max = 100)
        @NoControlCharacters
        String city,

        @Schema(description = "Sigla da UF", example = "SP")
        BrazilianState state,

        @Schema(description = "Região de atendimento, definida pela operação", example = "Centro", maxLength = 60)
        @NullOrNotBlank
        @Size(max = 60)
        @NoControlCharacters
        String region,

        @Schema(description = "Latitude em graus decimais", example = "-23.561414", minimum = "-90", maximum = "90")
        @DecimalMin("-90")
        @DecimalMax("90")
        Double latitude,

        @Schema(description = "Longitude em graus decimais", example = "-46.655881", minimum = "-180",
                maximum = "180")
        @DecimalMin("-180")
        @DecimalMax("180")
        Double longitude,

        @Schema(description = "Raio de check-in em metros, de 50 a 1000", example = "200",
                nullable = true)
        @Min(Store.MIN_CHECK_IN_RADIUS_METERS)
        @Max(Store.MAX_CHECK_IN_RADIUS_METERS)
        Integer checkInRadiusMeters,

        @Schema(description = "true remove o raio próprio, e a loja volta ao padrão; não pode vir junto com "
                + "checkInRadiusMeters", example = "false", nullable = true)
        Boolean useDefaultCheckInRadius) implements OptionalCoordinates {
}
