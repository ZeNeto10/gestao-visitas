package br.com.zeneto.api.auth.dto;

import br.com.zeneto.api.user.domain.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

@Schema(description = "Usuário logado")
public record CurrentUserResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90")
        UUID id,

        @Schema(example = "Maria Souza")
        String name,

        @Schema(example = "maria.souza@example.com")
        String email,

        @Schema(description = "Perfil atual; pode ser diferente do que está no token, se mudou depois do login",
                example = "SUPERVISOR")
        Role role) {
}
