package br.com.zeneto.api.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Token de acesso emitido")
public record LoginResponse(

        @Schema(description = "JWT assinado com RS256", example = "eyJhbGciOiJSUzI1NiJ9...")
        String accessToken,

        @Schema(description = "Tipo do token", example = "Bearer")
        String tokenType,

        @Schema(description = "Validade do token em segundos", example = "3600")
        long expiresIn) {

    /** Omite o token: o Spring registra o corpo da resposta em log no nível DEBUG. */
    @Override
    public String toString() {
        return "LoginResponse[accessToken=***, tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
