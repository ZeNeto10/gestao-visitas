package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.visit.domain.VisitStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Schema(description = "Visita na listagem, sem o checklist")
public record VisitSummaryResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92")
        UUID id,

        @Schema(example = VisitResponse.STORE_EXAMPLE)
        VisitResponse.Reference store,

        @Schema(example = VisitResponse.PROMOTER_EXAMPLE)
        VisitResponse.Reference promoter,

        @Schema(description = "Quem agendou", example = VisitResponse.SUPERVISOR_EXAMPLE)
        VisitResponse.Reference supervisor,

        @Schema(description = "Data no fuso da operação", example = "2026-12-21")
        LocalDate scheduledDate,

        @Schema(example = "SCHEDULED")
        VisitStatus status,

        @Schema(example = "Conferir a gôndola de bebidas", nullable = true)
        String notes,

        @Schema(description = "Se a visita foi concluída com itens pendentes; nulo enquanto não for concluída",
                example = "true", nullable = true)
        Boolean completedWithPendingItems,

        @Schema(description = "Itens pendentes no encerramento; nulo enquanto a visita não for concluída",
                example = "1", nullable = true)
        Integer pendingItemsCount,

        @Schema(description = "Se o supervisor encerrou a visita no lugar do check-out", example = "false")
        boolean closedBySupervisor,

        @Schema(description = "Data de criação em UTC (ISO-8601)", example = "2026-12-19T15:00:00Z")
        Instant createdAt) {
}
