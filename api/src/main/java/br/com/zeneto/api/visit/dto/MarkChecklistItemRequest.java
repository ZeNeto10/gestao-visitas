package br.com.zeneto.api.visit.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Situação do item do checklist")
public record MarkChecklistItemRequest(

        @Schema(description = "true marca o item como feito; false desmarca", example = "true")
        @NotNull
        Boolean done) {
}
