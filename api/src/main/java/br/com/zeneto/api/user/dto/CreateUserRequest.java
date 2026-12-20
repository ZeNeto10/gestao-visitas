package br.com.zeneto.api.user.dto;

import br.com.zeneto.api.shared.validation.MaxUtf8Bytes;
import br.com.zeneto.api.shared.validation.NoControlCharacters;
import br.com.zeneto.api.user.domain.Role;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Dados para cadastro de usuário")
public record CreateUserRequest(

        @Schema(description = "Nome completo", example = "Maria Souza", maxLength = 120)
        @NotBlank
        @Size(max = 120)
        @NoControlCharacters
        String name,

        @Schema(description = "E-mail (único, sem diferenciar maiúsculas)", example = "maria.souza@example.com",
                maxLength = 254)
        @NotBlank
        @Email
        @Size(max = 254)
        String email,

        @Schema(description = "Senha com no mínimo 8 caracteres e no máximo 72 bytes", example = "S3nh@Forte",
                minLength = 8, accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank
        @Size(min = 8, message = "deve ter no mínimo 8 caracteres")
        @MaxUtf8Bytes(72)
        String password,

        @Schema(description = "Perfil de acesso", example = "PROMOTER")
        @NotNull
        Role role) {

    /** Omite a senha: o Spring registra o corpo da requisição em log no nível DEBUG. */
    @Override
    public String toString() {
        return "CreateUserRequest[role=" + role + ", password=***]";
    }
}
