package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.shared.validation.FourDigitYear;
import br.com.zeneto.api.shared.validation.NoControlCharacters;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Dados para agendamento de visita")
public record ScheduleVisitRequest(

        @Schema(description = "Loja ativa a visitar", example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90")
        @NotNull
        UUID storeId,

        @Schema(description = "Usuário ativo com perfil PROMOTER", example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d91")
        @NotNull
        UUID promoterId,

        @Schema(description = "Data da visita no fuso da operação; de hoje até 1 ano à frente", example = "2026-12-21")
        @NotNull
        @FourDigitYear
        LocalDate scheduledDate,

        @Schema(description = "Observações; aceita quebras de linha", example = "Conferir a gôndola de bebidas",
                maxLength = 1000)
        @Size(max = 1000)
        @Pattern(regexp = "[[\\P{Cc}\\r\\n\\t]&&[^\\p{Cs}]]*", message = "não deve conter caracteres de controle")
        String notes,

        @Schema(description = "Itens iniciais do checklist, na ordem de exibição; opcional",
                example = "[\"Fotografar a gôndola\", \"Repor o estoque\"]")
        @Size(max = 50)
        List<@NotBlank @Size(max = 200) @NoControlCharacters String> checklist) {

    public ScheduleVisitRequest {
        // Copia manual: List.copyOf rejeitaria itens nulos antes da validação, que informa qual item está errado
        checklist = checklist == null ? List.of() : checklist;
    }
}
