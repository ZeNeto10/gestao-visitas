package br.com.zeneto.api.visit.controller;

import br.com.zeneto.api.shared.security.CurrentUserId;
import br.com.zeneto.api.shared.security.Roles;
import br.com.zeneto.api.shared.validation.SortableBy;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.visit.domain.Viewer;
import br.com.zeneto.api.visit.dto.CancelVisitRequest;
import br.com.zeneto.api.visit.dto.CheckInRequest;
import br.com.zeneto.api.visit.dto.CheckOutRequest;
import br.com.zeneto.api.visit.dto.CloseVisitRequest;
import br.com.zeneto.api.visit.dto.MarkChecklistItemRequest;
import br.com.zeneto.api.visit.dto.MissVisitRequest;
import br.com.zeneto.api.visit.dto.ScheduleVisitRequest;
import br.com.zeneto.api.visit.dto.VisitFilter;
import br.com.zeneto.api.visit.dto.VisitResponse;
import br.com.zeneto.api.visit.dto.VisitSummaryResponse;
import br.com.zeneto.api.visit.service.VisitExecutionService;
import br.com.zeneto.api.visit.service.VisitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Arrays;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/visits")
@Tag(name = "Visitas", description = "Agendamento e acompanhamento de visitas")
@ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
        content = @Content(mediaType = VisitController.PROBLEM_JSON,
                schema = @Schema(implementation = ProblemDetail.class)))
public class VisitController {

    static final String PROBLEM_JSON = "application/problem+json";

    private final VisitService visitService;
    private final VisitExecutionService visitExecutionService;

    public VisitController(VisitService visitService, VisitExecutionService visitExecutionService) {
        this.visitService = visitService;
        this.visitExecutionService = visitExecutionService;
    }

    @PostMapping
    @Operation(summary = "Agenda uma visita",
            description = "Somente SUPERVISOR. Exige loja ativa, promotor ativo e data entre hoje e 1 ano à frente, no "
                    + "fuso da operação. O checklist inicial é opcional. Nas recusas 404, "
                    + "409 e 422, errors indica o campo que causou a recusa.")
    @ApiResponse(responseCode = "201", description = "Visita agendada; header Location aponta para o recurso")
    @ApiResponse(responseCode = "400", description = "Dados inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"storeId","message":"não deve ser nulo"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Loja ou promotor inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Loja não encontrada.",\
                            "errors":[{"field":"storeId","message":"Loja não encontrada."}]}""")))
    @ApiResponse(responseCode = "409", description = "O promotor já tem visita a esta loja nesta data (visitas canceladas ou não realizadas não contam)",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Este promotor já tem uma visita a esta loja nesta data.",\
                            "errors":[{"field":"scheduledDate","message":"Este promotor já tem uma visita a esta loja nesta data."}]}""")))
    @ApiResponse(responseCode = "422", description = "Data passada ou a mais de 1 ano, loja inativa ou usuário que não é promotor ativo",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"A visita não pode ser agendada para uma data passada.",\
                            "errors":[{"field":"scheduledDate","message":"A visita não pode ser agendada para uma data passada."}]}""")))
    public ResponseEntity<VisitResponse> schedule(@Valid @RequestBody ScheduleVisitRequest request,
            @CurrentUserId UUID currentUserId) {
        VisitResponse created = visitService.schedule(request, currentUserId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "Lista visitas com paginação e filtros",
            description = "Filtros opcionais e combináveis; from e to são inclusivos. PROMOTER vê apenas as próprias "
                    + "visitas, e o filtro promoterId é ignorado. Não traz o checklist: consulte a visita pelo id. "
                    + "Ordenação por scheduledDate, status ou createdAt. Padrão: 20 por página (máx. 100), da data "
                    + "mais distante para a mais antiga.")
    @ApiResponse(responseCode = "200", description = "Página de visitas")
    @ApiResponse(responseCode = "400", description = "Filtro, paginação ou ordenação inválidos",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"from",\
                            "message":"a data inicial não pode ser posterior à data final (to)"}]}""")))
    public PagedModel<VisitSummaryResponse> list(
            @ParameterObject @Valid VisitFilter filter,
            @ParameterObject @SortableBy({"scheduledDate", "status", "createdAt"})
            @PageableDefault(size = 20, sort = "scheduledDate", direction = Sort.Direction.DESC)
            Pageable pageable,
            @CurrentUserId UUID currentUserId,
            @Parameter(hidden = true) Authentication authentication) {
        return new PagedModel<>(visitService.findAll(filter, viewer(currentUserId, authentication), pageable));
    }

    @GetMapping("/me/today")
    @Operation(summary = "Lista as visitas de hoje do promotor autenticado",
            description = "Somente PROMOTER. O dia é o do servidor, no fuso da operação. "
                    + "Inclui todas as situações e não traz o checklist. Ordenação por scheduledDate, status ou "
                    + "createdAt. Padrão: 20 por página (máx. 100), da data mais próxima para a mais distante.")
    @ApiResponse(responseCode = "200", description = "Página de visitas")
    @ApiResponse(responseCode = "400", description = "Paginação ou ordenação inválidas",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"sort",\
                            "message":"ordenação permitida somente por: [scheduledDate, status, createdAt]"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil PROMOTER",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PagedModel<VisitSummaryResponse> listToday(
            @ParameterObject @SortableBy({"scheduledDate", "status", "createdAt"})
            @PageableDefault(size = 20, sort = "scheduledDate", direction = Sort.Direction.ASC)
            Pageable pageable,
            @CurrentUserId UUID currentUserId) {
        return new PagedModel<>(visitService.findToday(currentUserId, pageable));
    }

    @GetMapping("/me/week")
    @Operation(summary = "Lista as visitas da semana do promotor autenticado",
            description = "Somente PROMOTER. Semana atual, de segunda a domingo, no fuso da operação. "
                    + "Inclui todas as situações e não traz o checklist. Ordenação por scheduledDate, status ou "
                    + "createdAt. Padrão: 20 por página (máx. 100), da data mais próxima para a mais distante.")
    @ApiResponse(responseCode = "200", description = "Página de visitas")
    @ApiResponse(responseCode = "400", description = "Paginação ou ordenação inválidas",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"sort",\
                            "message":"ordenação permitida somente por: [scheduledDate, status, createdAt]"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil PROMOTER",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    public PagedModel<VisitSummaryResponse> listCurrentWeek(
            @ParameterObject @SortableBy({"scheduledDate", "status", "createdAt"})
            @PageableDefault(size = 20, sort = "scheduledDate", direction = Sort.Direction.ASC)
            Pageable pageable,
            @CurrentUserId UUID currentUserId) {
        return new PagedModel<>(visitService.findCurrentWeek(currentUserId, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulta uma visita pelo id",
            description = "PROMOTER só consulta as próprias visitas; as demais respondem 404.")
    @ApiResponse(responseCode = "200", description = "Visita encontrada")
    @ApiResponse(responseCode = "404", description = "Visita não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Visita não encontrada."}""")))
    public VisitResponse findById(@PathVariable UUID id, @CurrentUserId UUID currentUserId,
            @Parameter(hidden = true) Authentication authentication) {
        return visitService.findById(id, viewer(currentUserId, authentication));
    }

    @PatchMapping("/{id}/check-in")
    @Operation(summary = "Faz o check-in em uma visita",
            description = "Somente o PROMOTER da visita, na data agendada e dentro do raio da loja (padrão de 100 m). A "
                    + "visita passa a IN_PROGRESS. A precisão do GPS é guardada só para auditoria.")
    @ApiResponse(responseCode = "200", description = "Visita iniciada")
    @ApiResponse(responseCode = "400", description = "Localização ausente ou inválida",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"longitude","message":"não deve ser nulo"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil PROMOTER ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como promotor."}""")))
    @ApiResponse(responseCode = "404", description = "Visita não encontrada ou de outro promotor",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Visita não encontrada."}""")))
    @ApiResponse(responseCode = "409", description = "A visita foi alterada por outra requisição ao mesmo tempo",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"type":"urn:gestao-visitas:problem:concurrent-update",\
                            "title":"Conflito de atualização concorrente",\
                            "detail":"O recurso foi alterado por outra requisição. Recarregue os dados e tente novamente."}""")))
    @ApiResponse(responseCode = "422", description = "Fora do raio, em outra data, visita já iniciada ou encerrada, "
            + "ou promotor com outra visita em andamento",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Você está a 500 m da loja. O check-in só é permitido a até 100 m de distância."}""")))
    public VisitResponse checkIn(@PathVariable UUID id, @Valid @RequestBody CheckInRequest request,
            @CurrentUserId UUID currentUserId) {
        return visitExecutionService.checkIn(id, currentUserId, request);
    }

    @PatchMapping("/{id}/checklist/{itemId}")
    @Operation(summary = "Marca ou desmarca um item do checklist",
            description = "Somente o PROMOTER da visita, com ela em andamento. Repetir o mesmo valor não tem efeito.")
    @ApiResponse(responseCode = "200", description = "Visita com o checklist atualizado")
    @ApiResponse(responseCode = "400", description = "Campo done ausente ou inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"done","message":"não deve ser nulo"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil PROMOTER ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como promotor."}""")))
    @ApiResponse(responseCode = "404", description = "Visita não encontrada ou de outro promotor, ou item inexistente",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Item do checklist não encontrado."}""")))
    @ApiResponse(responseCode = "422", description = "Visita ainda não iniciada ou já encerrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Só é possível alterar o checklist de uma visita em andamento."}""")))
    public VisitResponse markChecklistItem(@PathVariable UUID id, @PathVariable UUID itemId,
            @Valid @RequestBody MarkChecklistItemRequest request, @CurrentUserId UUID currentUserId) {
        return visitExecutionService.markChecklistItem(id, itemId, currentUserId, request.done());
    }

    @PatchMapping("/{id}/check-out")
    @Operation(summary = "Faz o check-out de uma visita",
            description = "Somente o PROMOTER da visita, com ela em andamento, mesmo depois da meia-noite. A visita passa "
                    + "a COMPLETED e registra quantos itens do checklist ficaram pendentes. A localização, assim como o "
                    + "corpo da requisição, é opcional e guardada só para auditoria.")
    @ApiResponse(responseCode = "200", description = "Visita concluída")
    @ApiResponse(responseCode = "400", description = "Localização inválida ou incompleta",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"longitude",\
                            "message":"latitude e longitude devem ser informadas juntas"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil PROMOTER ou desativado",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Seu usuário não está mais ativo como promotor."}""")))
    @ApiResponse(responseCode = "404", description = "Visita não encontrada ou de outro promotor",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Visita não encontrada."}""")))
    @ApiResponse(responseCode = "422", description = "Visita ainda não iniciada ou já encerrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Só é possível fazer check-out de uma visita em andamento."}""")))
    public VisitResponse checkOut(@PathVariable UUID id,
            @Valid @RequestBody(required = false) CheckOutRequest request, @CurrentUserId UUID currentUserId) {
        return visitExecutionService.checkOut(id, currentUserId, request);
    }

    @PatchMapping("/{id}/cancel")
    @Operation(summary = "Cancela uma visita",
            description = "Somente SUPERVISOR. Só visitas SCHEDULED; o motivo é obrigatório. O horário e o id de quem "
                    + "cancelou ficam em dismissal.")
    @ApiResponse(responseCode = "200", description = "Visita cancelada")
    @ApiResponse(responseCode = "400", description = "Motivo ausente ou inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"reason","message":"não deve estar em branco"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Visita não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Visita não encontrada."}""")))
    @ApiResponse(responseCode = "409", description = "A visita foi alterada por outra requisição ao mesmo tempo",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"type":"urn:gestao-visitas:problem:concurrent-update",\
                            "title":"Conflito de atualização concorrente",\
                            "detail":"O recurso foi alterado por outra requisição. Recarregue os dados e tente novamente."}""")))
    @ApiResponse(responseCode = "422", description = "Visita já iniciada ou encerrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Só é possível cancelar uma visita agendada e ainda não iniciada."}""")))
    public VisitResponse cancel(@PathVariable UUID id, @CurrentUserId UUID currentUserId,
            @Valid @RequestBody CancelVisitRequest request) {
        return visitService.cancel(id, currentUserId, request.reason());
    }

    @PatchMapping("/{id}/miss")
    @Operation(summary = "Marca uma visita como não realizada",
            description = "Somente SUPERVISOR. Só visitas SCHEDULED e a partir da data agendada, no fuso da operação. "
                    + "O motivo é opcional, assim como o corpo da requisição. O horário e o id de quem marcou "
                    + "ficam em dismissal.")
    @ApiResponse(responseCode = "200", description = "Visita marcada como não realizada")
    @ApiResponse(responseCode = "400", description = "Motivo inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"reason","message":"não deve estar em branco"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Visita não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Visita não encontrada."}""")))
    @ApiResponse(responseCode = "409", description = "A visita foi alterada por outra requisição ao mesmo tempo",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"type":"urn:gestao-visitas:problem:concurrent-update",\
                            "title":"Conflito de atualização concorrente",\
                            "detail":"O recurso foi alterado por outra requisição. Recarregue os dados e tente novamente."}""")))
    @ApiResponse(responseCode = "422", description = "Visita já iniciada ou encerrada, ou data agendada ainda não chegou",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"A visita só pode ser marcada como não realizada a partir da data agendada."}""")))
    public VisitResponse miss(@PathVariable UUID id, @CurrentUserId UUID currentUserId,
            @Valid @RequestBody(required = false) MissVisitRequest request) {
        return visitService.miss(id, currentUserId, request == null ? null : request.reason());
    }

    @PatchMapping("/{id}/close")
    @Operation(summary = "Encerra uma visita cujo check-out foi esquecido",
            description = "Somente SUPERVISOR. Só visitas IN_PROGRESS, que passam a COMPLETED com closedBySupervisor. O "
                    + "horário fica em closure, e checkOut continua nulo. O motivo é opcional, assim como o corpo da "
                    + "requisição.")
    @ApiResponse(responseCode = "200", description = "Visita encerrada")
    @ApiResponse(responseCode = "400", description = "Motivo inválido",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"errors":[{"field":"reason","message":"não deve estar em branco"}]}""")))
    @ApiResponse(responseCode = "403", description = "Usuário sem o perfil SUPERVISOR",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class)))
    @ApiResponse(responseCode = "404", description = "Visita não encontrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Visita não encontrada."}""")))
    @ApiResponse(responseCode = "422", description = "Visita ainda não iniciada ou já encerrada",
            content = @Content(mediaType = PROBLEM_JSON, schema = @Schema(implementation = ProblemDetail.class),
                    examples = @ExampleObject("""
                            {"detail":"Só é possível encerrar uma visita em andamento."}""")))
    public VisitResponse close(@PathVariable UUID id,
            @Valid @RequestBody(required = false) CloseVisitRequest request, @CurrentUserId UUID currentUserId) {
        return visitService.close(id, currentUserId, request == null ? null : request.reason());
    }

    /** O perfil é o do token, o mesmo que a configuração de segurança confere. */
    private static Viewer viewer(UUID userId, Authentication authentication) {
        Role role = Arrays.stream(Role.values())
                .filter(candidate -> Roles.hasAny(authentication, candidate.name()))
                .findFirst()
                .orElseThrow();
        return new Viewer(userId, role);
    }
}
