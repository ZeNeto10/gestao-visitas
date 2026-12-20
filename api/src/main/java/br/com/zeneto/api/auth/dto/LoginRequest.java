package br.com.zeneto.api.auth.dto;

import br.com.zeneto.api.shared.validation.MaxUtf8Bytes;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Credenciais de acesso")
public record LoginRequest(

        @Schema(description = "E-mail cadastrado", example = "maria.souza@example.com", maxLength = 254)
        @NotBlank
        @Email
        @Size(max = 254)
        String email,

        @Schema(description = "Senha", example = "S3nh@Forte", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank
        @MaxUtf8Bytes(72)
        String password) {

    /** Omite a senha: o Spring registra o corpo da requisição em log no nível DEBUG. */
    @Override
    public String toString() {
        return "LoginRequest[password=***]";
    }
}
