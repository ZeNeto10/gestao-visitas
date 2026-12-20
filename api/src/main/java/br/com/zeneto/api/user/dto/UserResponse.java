package br.com.zeneto.api.user.dto;

import br.com.zeneto.api.user.domain.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Usuário cadastrado (a senha nunca é retornada)")
public record UserResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90")
        UUID id,

        @Schema(example = "Maria Souza")
        String name,

        @Schema(example = "maria.souza@example.com")
        String email,

        @Schema(example = "PROMOTER")
        Role role,

        @Schema(example = "true")
        boolean active,

        @Schema(description = "Data de criação em UTC (ISO-8601)", example = "2026-12-09T15:00:00Z")
        Instant createdAt) {
}
