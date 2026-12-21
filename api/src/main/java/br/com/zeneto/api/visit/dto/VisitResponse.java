package br.com.zeneto.api.visit.dto;

import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.visit.domain.VisitAction;
import br.com.zeneto.api.visit.domain.VisitStatus;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Schema(description = "Visita com seu checklist")
public record VisitResponse(

        @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92")
        UUID id,

        StoreReference store,

        Reference promoter,

        @Schema(description = "Quem agendou")
        Reference supervisor,

        @Schema(description = "Data no fuso da operação", example = "2026-12-21")
        LocalDate scheduledDate,

        @Schema(example = "SCHEDULED")
        VisitStatus status,

        @ArraySchema(arraySchema = @Schema(description = "Ações que o usuário autenticado pode executar agora. "
                + "Variam com o perfil e, para o PROMOTER, só existem nas próprias visitas. A API ainda pode recusar "
                + "uma delas pelo que depende de outros dados: a distância até a loja ou outra visita em andamento."),
                schema = @Schema(implementation = VisitAction.class))
        List<VisitAction> allowedActions,

        @Schema(description = "Motivo do cancelamento, da não realização ou do encerramento pelo supervisor",
                example = "Loja em reforma", nullable = true)
        String statusReason,

        @Schema(example = "Conferir a gôndola de bebidas", nullable = true)
        String notes,

        List<Item> checklist,

        @Schema(description = "Nulo enquanto a visita não for iniciada", nullable = true)
        CheckIn checkIn,

        @Schema(description = "Nulo enquanto o promotor não fizer o check-out", nullable = true)
        CheckOut checkOut,

        @Schema(description = "Se o supervisor encerrou a visita no lugar do check-out", example = "false")
        boolean closedBySupervisor,

        @Schema(description = "Nulo se a visita não foi encerrada pelo supervisor", nullable = true)
        Closure closure,

        @Schema(description = "Nulo se a visita não foi cancelada nem marcada como não realizada, ou se isso aconteceu "
                + "antes da versão 1.1.0", nullable = true)
        Dismissal dismissal,

        @Schema(description = "Se a visita foi concluída com itens pendentes; nulo enquanto não for concluída",
                example = "true", nullable = true)
        Boolean completedWithPendingItems,

        @Schema(description = "Itens pendentes no encerramento; nulo enquanto a visita não for concluída",
                example = "1", nullable = true)
        Integer pendingItemsCount,

        @Schema(description = "Data de criação em UTC (ISO-8601)", example = "2026-12-19T15:00:00Z")
        Instant createdAt) {

    @Schema(name = "VisitStore", description = "Loja da visita, com os dados atuais do cadastro")
    public record StoreReference(
            @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90") UUID id,
            @Schema(example = "Mercado Aurora") String name,
            @Schema(example = "Avenida Paulista, 1578") String address,
            @Schema(example = "São Paulo") String city,
            @Schema(description = "Sigla da UF", example = "SP") BrazilianState state) {
    }

    @Schema(name = "VisitReference", description = "Identificação resumida")
    public record Reference(
            UUID id,
            String name) {
    }

    @Schema(name = "VisitCheckIn", description = "Horário e localização do check-in")
    public record CheckIn(
            @Schema(description = "Horário em UTC (ISO-8601)", example = "2026-12-21T13:05:00Z") Instant at,
            @Schema(example = "-23.561414") double latitude,
            @Schema(example = "-46.655881") double longitude,
            @Schema(description = "Precisão do GPS em metros, se informada", example = "12.5", nullable = true)
            Double accuracy,
            @Schema(description = "Distância até a loja calculada no check-in, em metros, arredondada para cima como "
                    + "na mensagem de recusa; nula nas visitas iniciadas antes da versão 1.3.0",
                    example = "42", nullable = true)
            Integer distanceMeters,
            @Schema(description = "Raio de check-in que valia no momento, próprio da loja ou o padrão; nulo nas "
                    + "visitas iniciadas antes da versão 1.3.0", example = "100", nullable = true)
            Integer radiusMeters) {
    }

    @Schema(name = "VisitCheckOut", description = "Horário do check-out e localização, se informada")
    public record CheckOut(
            @Schema(description = "Horário em UTC (ISO-8601)", example = "2026-12-21T14:20:00Z") Instant at,
            @Schema(example = "-23.561414", nullable = true) Double latitude,
            @Schema(example = "-46.655881", nullable = true) Double longitude,
            @Schema(description = "Precisão do GPS em metros", example = "12.5", nullable = true) Double accuracy) {
    }

    @Schema(name = "VisitClosure", description = "Encerramento pelo supervisor")
    public record Closure(
            @Schema(description = "Horário em UTC (ISO-8601)", example = "2026-12-22T11:00:00Z") Instant at,
            Reference by) {
    }

    @Schema(name = "VisitDismissal", description = "Cancelamento ou registro de visita não realizada")
    public record Dismissal(
            @Schema(description = "Horário em UTC (ISO-8601)", example = "2026-12-21T12:00:00Z") Instant at,
            @Schema(description = "Id de quem cancelou ou marcou; nulo no cancelamento automático",
                    example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d94", nullable = true)
            UUID byId) {
    }

    @Schema(name = "ChecklistItem", description = "Item do checklist")
    public record Item(
            @Schema(example = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d93") UUID id,
            @Schema(example = "Fotografar a gôndola") String description,
            @Schema(example = "false") boolean done) {
    }
}
