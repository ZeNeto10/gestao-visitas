package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.visit.domain.VisitAction;
import br.com.zeneto.api.visit.domain.VisitStatus;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Visita na listagem, sem o checklist")
public record VisitSummaryResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92")
        UUID id,

        VisitResponse.StoreReference store,

        VisitResponse.Reference promoter,

        @Schema(description = "Quem agendou")
        VisitResponse.Reference supervisor,

        @Schema(description = "Data no fuso da operação", example = "2026-12-21")
        LocalDate scheduledDate,

        @Schema(example = "SCHEDULED")
        VisitStatus status,

        @ArraySchema(arraySchema = @Schema(description = "Ações que o usuário autenticado pode executar agora. "
                + "Variam com o perfil e, para o PROMOTER, só existem nas próprias visitas. A API ainda pode recusar "
                + "uma delas pelo que depende de outros dados: a distância até a loja ou outra visita em andamento."),
                schema = @Schema(implementation = VisitAction.class))
        List<VisitAction> allowedActions,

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
