package br.com.zeneto.api.visit.controller;

import br.com.zeneto.api.store.domain.BrazilianState;
import br.com.zeneto.api.visit.domain.VisitStatus;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.dto.VisitResponse.CheckIn;
import br.com.zeneto.api.visit.dto.VisitResponse.CheckOut;
import br.com.zeneto.api.visit.dto.VisitResponse.Closure;
import br.com.zeneto.api.visit.dto.VisitResponse.Dismissal;
import br.com.zeneto.api.visit.dto.VisitResponse.Item;
import br.com.zeneto.api.visit.dto.VisitResponse.Reference;
import br.com.zeneto.api.visit.dto.VisitResponse.StoreReference;
import br.com.zeneto.api.visit.dto.VisitSummaryResponse;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.MediaType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Exemplos de sucesso das visitas na documentação OpenAPI, um para cada situação.
 *
 * <p>Os exemplos por campo ({@code @Schema(example)}) se combinariam em uma visita impossível, como uma agendada com
 * itens pendentes. Aqui eles são montados com os próprios DTOs, então acompanham qualquer mudança no formato.
 */
@Component
class VisitExampleCustomizer implements OpenApiCustomizer {

    private static final String VISITS = "/api/v1/visits";

    private static final StoreReference STORE = new StoreReference(
            UUID.fromString("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d90"), "Mercado Aurora", "Avenida Paulista, 1578",
            "São Paulo", BrazilianState.SP);
    private static final Reference PROMOTER = reference("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d91", "Diego Dias");
    private static final Reference SUPERVISOR = reference("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d94", "Bruno Barbosa");

    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 21);
    private static final CheckIn CHECK_IN = new CheckIn(Instant.parse("2026-12-21T13:05:00Z"), -23.561414, -46.655881, 12.5);
    private static final CheckOut CHECK_OUT = new CheckOut(Instant.parse("2026-12-21T14:20:00Z"), -23.561414, -46.655881, 12.5);
    private static final Closure CLOSURE = new Closure(Instant.parse("2026-12-22T11:00:00Z"), SUPERVISOR);
    private static final Dismissal DISMISSAL =
            new Dismissal(Instant.parse("2026-12-21T12:00:00Z"), SUPERVISOR.id());

    private static final VisitResponse SCHEDULED = visit(VisitStatus.SCHEDULED, null, false, null, null, null, null);
    private static final VisitResponse STARTED = visit(VisitStatus.IN_PROGRESS, null, false, CHECK_IN, null, null, null);
    private static final VisitResponse IN_PROGRESS = visit(VisitStatus.IN_PROGRESS, null, true, CHECK_IN, null, null, null);
    private static final VisitResponse COMPLETED = visit(VisitStatus.COMPLETED, null, true, CHECK_IN, CHECK_OUT, null, null);
    private static final VisitResponse CLOSED =
            visit(VisitStatus.COMPLETED, "Promotor esqueceu o check-out", true, CHECK_IN, null, CLOSURE, null);
    private static final VisitResponse CANCELED =
            visit(VisitStatus.CANCELED, "Loja em reforma", false, null, null, null, DISMISSAL);
    private static final VisitResponse MISSED =
            visit(VisitStatus.MISSED, "Promotor não compareceu", false, null, null, null, DISMISSAL);

    private final JsonMapper jsonMapper;

    VisitExampleCustomizer(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void customise(OpenAPI openApi) {
        success(openApi.getPaths().get(VISITS).getPost(), "201").setExample(json(SCHEDULED));
        VisitSummaryResponse completed = summary(COMPLETED, "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92", MONDAY);
        VisitSummaryResponse scheduled =
                summary(SCHEDULED, "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d95", MONDAY.plusDays(1));
        success(openApi.getPaths().get(VISITS).getGet(), "200").setExample(page(scheduled, completed));
        success(openApi.getPaths().get(VISITS + "/me/week").getGet(), "200").setExample(page(completed, scheduled));
        success(openApi.getPaths().get(VISITS + "/me/today").getGet(), "200")
                .setExample(page(summary(IN_PROGRESS, "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92", MONDAY)));

        MediaType byId = success(openApi.getPaths().get(VISITS + "/{id}").getGet(), "200");
        Map<String, VisitResponse> bySituation = new LinkedHashMap<>();
        bySituation.put("Agendada", SCHEDULED);
        bySituation.put("Em andamento", IN_PROGRESS);
        bySituation.put("Concluída com item pendente", COMPLETED);
        bySituation.put("Encerrada pelo supervisor", CLOSED);
        bySituation.put("Cancelada", CANCELED);
        bySituation.put("Não realizada", MISSED);
        bySituation.forEach((name, visit) -> byId.addExamples(name, new Example().value(json(visit))));

        Map.of("check-in", STARTED,
                "checklist/{itemId}", IN_PROGRESS,
                "check-out", COMPLETED,
                "cancel", CANCELED,
                "miss", MISSED,
                "close", CLOSED).forEach((action, visit) ->
                success(openApi.getPaths().get(VISITS + "/{id}/" + action).getPatch(), "200").setExample(json(visit)));
    }

    private static MediaType success(Operation operation, String status) {
        return operation.getResponses().get(status).getContent().get("application/json");
    }

    private Object page(VisitSummaryResponse... visits) {
        return json(new PagedModel<>(new PageImpl<>(List.of(visits), PageRequest.of(0, 20), visits.length)));
    }

    private Object json(Object value) {
        return jsonMapper.convertValue(value, Map.class);
    }

    private static VisitResponse visit(VisitStatus status, String statusReason, boolean firstItemDone,
            CheckIn checkIn, CheckOut checkOut, Closure closure, Dismissal dismissal) {
        List<Item> checklist = List.of(
                new Item(UUID.fromString("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d93"), "Fotografar a gôndola", firstItemDone),
                new Item(UUID.fromString("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d96"), "Repor o estoque", false));
        boolean completed = status == VisitStatus.COMPLETED;
        return new VisitResponse(UUID.fromString("019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92"), STORE, PROMOTER, SUPERVISOR,
                MONDAY, status, statusReason, "Conferir a gôndola de bebidas", checklist, checkIn, checkOut,
                closure != null, closure, dismissal, completed ? true : null, completed ? 1 : null,
                Instant.parse("2026-12-19T15:00:00Z"));
    }

    private static VisitSummaryResponse summary(VisitResponse visit, String id, LocalDate scheduledDate) {
        return new VisitSummaryResponse(UUID.fromString(id), visit.store(), visit.promoter(), visit.supervisor(),
                scheduledDate, visit.status(), visit.notes(), visit.completedWithPendingItems(),
                visit.pendingItemsCount(), visit.closedBySupervisor(), visit.createdAt());
    }

    private static Reference reference(String id, String name) {
        return new Reference(UUID.fromString(id), name);
    }
}
