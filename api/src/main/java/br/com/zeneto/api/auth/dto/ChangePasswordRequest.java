package br.com.zeneto.api.auth.dto;

import br.com.zeneto.api.shared.validation.MaxUtf8Bytes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Troca da própria senha")
public record ChangePasswordRequest(

        @Schema(description = "Senha atual", example = "S3nh@Forte", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank
        @MaxUtf8Bytes(72)
        String currentPassword,

        @Schema(description = "Nova senha, diferente da atual, com no mínimo 8 caracteres e no máximo 72 bytes",
                example = "N0va@Senha", minLength = 8, accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank
        @Size(min = 8, message = "deve ter no mínimo 8 caracteres")
        @MaxUtf8Bytes(72)
        String newPassword) {

    /** Omite as senhas: o Spring registra o corpo da requisição em log no nível DEBUG. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
    }
}
