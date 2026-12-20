package br.com.zeneto.api.shared.web;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Resultado da desativação")
public record DeactivationResponse(

        @Schema(description = "Visitas agendadas, de hoje em diante, canceladas automaticamente", example = "3")
        int canceledVisits) {
}
