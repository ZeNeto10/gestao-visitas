package br.com.zeneto.api.user.dto;

import br.com.zeneto.api.shared.validation.MaxUtf8Bytes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Redefinição da senha de outro usuário")
public record ResetPasswordRequest(

        @Schema(description = "Nova senha com no mínimo 8 caracteres e no máximo 72 bytes", example = "N0va@Senha",
                minLength = 8, accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank
        @Size(min = 8, message = "deve ter no mínimo 8 caracteres")
        @MaxUtf8Bytes(72)
        String newPassword) {

    /** Omite a senha: o Spring registra o corpo da requisição em log no nível DEBUG. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[newPassword=***]";
    }
}
