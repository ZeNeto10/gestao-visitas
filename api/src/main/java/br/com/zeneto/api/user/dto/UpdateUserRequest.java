package br.com.zeneto.api.user.dto;

import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.user.domain.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Alteração parcial de usuário: campos ausentes ou nulos não são alterados")
public record UpdateUserRequest(

        @Schema(description = "Nome completo", example = "Maria Souza Lima", maxLength = 120)
        @Pattern(regexp = "(?s).*\\S.*", message = "não deve estar em branco")
        @Size(max = 120)
        @NoControlCharacters
        String name,

        @Schema(description = "Perfil de acesso", example = "SUPERVISOR")
        Role role) {
}
