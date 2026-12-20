package br.com.zeneto.api.shared.web;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.DomainException;
import br.com.zeneto.api.shared.exception.ForbiddenActionException;
import br.com.zeneto.api.shared.exception.InvalidCredentialsException;
import br.com.zeneto.api.shared.exception.PageOutOfRangeException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.exception.TooManyRequestsException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import jakarta.validation.Path;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.MethodParameter;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * Tradução global de exceções para respostas RFC 7807 ({@link ProblemDetail}).
 *
 * <p>Toda resposta de erro contém {@code type}, {@code title}, {@code status}, {@code detail},
 * {@code instance} e a propriedade {@code timestamp} (UTC). Erros de validação, e as
 * recusas do domínio causadas por um campo, incluem {@code errors}: lista de {@link FieldViolation}.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    static final String TYPE_PREFIX = "urn:gestao-visitas:problem:";
    static final String VALIDATION_DETAIL = "Um ou mais campos são inválidos.";
    static final String MALFORMED_BODY_DETAIL = "O corpo da requisição está ausente ou malformado.";
    static final String UNAUTHENTICATED_DETAIL = "Token de acesso ausente, inválido ou expirado.";
    static final String ACCESS_DENIED_DETAIL = "Você não tem permissão para acessar este recurso.";
    static final String REJECTED_URL_DETAIL = "A URL da requisição é inválida.";
    static final String OPTIMISTIC_LOCK_DETAIL =
            "O recurso foi alterado por outra requisição. Recarregue os dados e tente novamente.";
    static final String INTERNAL_ERROR_DETAIL =
            "Ocorreu um erro inesperado. Tente novamente mais tarde.";

    private static final Comparator<String> NULLS_FIRST = Comparator.nullsFirst(Comparator.naturalOrder());
    private static final Comparator<FieldViolation> VIOLATION_ORDER = Comparator
            .comparing(FieldViolation::field, NULLS_FIRST)
            .thenComparing(FieldViolation::message, NULLS_FIRST);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    // ---------------------------------------------------------------- 400

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Stream<FieldViolation> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), message(error)));
        Stream<FieldViolation> globalErrors = ex.getBindingResult().getGlobalErrors().stream()
                .map(error -> new FieldViolation(error.getObjectName(), error.getDefaultMessage()));
        ProblemDetail body = validationProblem(Stream.concat(fieldErrors, globalErrors));
        return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Stream<FieldViolation> violations = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldViolation(fieldName(result, error), error.getDefaultMessage())));
        ProblemDetail body = validationProblem(violations);
        return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        return withInstance(validationProblem(ex.getConstraintViolations().stream()
                .map(violation -> new FieldViolation(fieldName(violation), violation.getMessage()))), request);
    }

    /** Rede de segurança para ordenação por propriedade inexistente; a regra principal é {@code @SortableBy}. */
    @ExceptionHandler(PropertyReferenceException.class)
    ProblemDetail handleInvalidSortProperty(PropertyReferenceException ex, HttpServletRequest request) {
        return withInstance(validationProblem(Stream.of(new FieldViolation("sort",
                "propriedade de ordenação inválida: " + ex.getPropertyName()))), request);
    }

    @ExceptionHandler(PageOutOfRangeException.class)
    ProblemDetail handlePageOutOfRange(PageOutOfRangeException ex, HttpServletRequest request) {
        return withInstance(validationProblem(Stream.of(new FieldViolation("page", ex.getMessage()))), request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail body = ex.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()
                ? validationProblem(Stream.of(new FieldViolation(fieldName(mismatch), conversionMessage(mismatch.getTargetType()))))
                : problem(HttpStatus.BAD_REQUEST, "malformed-request", "Requisição malformada", MALFORMED_BODY_DETAIL);
        return handleExceptionInternal(ex, body, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** URL recusada pelo firewall do Spring Security (ex.: barra dupla); chega aqui pela cadeia de segurança. */
    @ExceptionHandler(RequestRejectedException.class)
    ProblemDetail handleRequestRejected(RequestRejectedException ex, HttpServletRequest request) {
        return withInstance(problem(HttpStatus.BAD_REQUEST, "malformed-request", "Requisição malformada",
                REJECTED_URL_DETAIL), request);
    }

    // ---------------------------------------------------------------- 401 / 403 / 404 / 409 / 422 / 429

    @ExceptionHandler(InvalidCredentialsException.class)
    ProblemDetail handleInvalidCredentials(InvalidCredentialsException ex, HttpServletRequest request) {
        return withInstance(problem(HttpStatus.UNAUTHORIZED, "invalid-credentials", "Credenciais inválidas",
                ex.getMessage()), request);
    }

    /** Token ausente, inválido ou expirado; chega aqui pela cadeia de segurança. */
    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return withInstance(problem(HttpStatus.UNAUTHORIZED, "unauthenticated", "Não autenticado",
                UNAUTHENTICATED_DETAIL), request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return withInstance(problem(HttpStatus.FORBIDDEN, "access-denied", "Acesso negado",
                ACCESS_DENIED_DETAIL), request);
    }

    @ExceptionHandler(ForbiddenActionException.class)
    ProblemDetail handleForbiddenAction(ForbiddenActionException ex, HttpServletRequest request) {
        return withInstance(problem(HttpStatus.FORBIDDEN, "access-denied", "Acesso negado", ex.getMessage()), request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    ProblemDetail handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        return withInstance(domainProblem(HttpStatus.NOT_FOUND, "resource-not-found", "Recurso não encontrado", ex),
                request);
    }

    @ExceptionHandler(ConflictException.class)
    ProblemDetail handleConflict(ConflictException ex, HttpServletRequest request) {
        return withInstance(domainProblem(HttpStatus.CONFLICT, "conflict", "Conflito", ex), request);
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ProblemDetail handleOptimisticLocking(ObjectOptimisticLockingFailureException ex, HttpServletRequest request) {
        log.atWarn()
                .addKeyValue("entity", ex.getPersistentClassName())
                .addKeyValue("entityId", ex.getIdentifier())
                .log("Conflito de atualização concorrente");
        return withInstance(problem(HttpStatus.CONFLICT, "concurrent-update",
                "Conflito de atualização concorrente", OPTIMISTIC_LOCK_DETAIL), request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    ProblemDetail handleBusinessRule(BusinessRuleException ex, HttpServletRequest request) {
        return withInstance(domainProblem(HttpStatus.UNPROCESSABLE_CONTENT, "business-rule-violation",
                "Regra de negócio violada", ex), request);
    }

    @ExceptionHandler(TooManyRequestsException.class)
    ResponseEntity<ProblemDetail> handleTooManyRequests(TooManyRequestsException ex, HttpServletRequest request) {
        ProblemDetail body = withInstance(problem(HttpStatus.TOO_MANY_REQUESTS, "too-many-requests",
                "Muitas requisições", ex.getMessage()), request);
        // Arredonda para cima: quem esperar o tempo informado não pode encontrar o bloqueio ainda ativo
        long seconds = ex.getRetryAfter().plusNanos(999_999_999).toSeconds();
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(body);
    }

    // ---------------------------------------------------------------- 500

    @ExceptionHandler(Exception.class)
    ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        log.atError()
                .setCause(ex)
                .addKeyValue("httpMethod", request.getMethod())
                .addKeyValue("path", request.getRequestURI())
                .addKeyValue("exceptionType", ex.getClass().getName())
                .log("Erro inesperado ao processar a requisição");
        return withInstance(problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Erro interno",
                INTERNAL_ERROR_DETAIL), request);
    }

    // ---------------------------------------------------------------- infraestrutura

    /**
     * Ponto único por onde passam as respostas tratadas pela classe base (405, 415, 404 de rota etc.),
     * garantindo {@code timestamp} e {@code instance} também nelas.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object body, HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problemDetail) {
            problemDetail.setProperty("timestamp", now());
            withInstance(problemDetail, ((ServletWebRequest) request).getRequest());
        }
        return response;
    }

    private static ProblemDetail withInstance(ProblemDetail problemDetail, HttpServletRequest request) {
        problemDetail.setInstance(URI.create(request.getRequestURI()));
        return problemDetail;
    }

    private ProblemDetail validationProblem(Stream<FieldViolation> violations) {
        List<FieldViolation> errors = violations.sorted(VIOLATION_ORDER).toList();
        ProblemDetail problemDetail = problem(HttpStatus.BAD_REQUEST, "validation-error",
                "Dados inválidos", VALIDATION_DETAIL);
        problemDetail.setProperty("errors", errors);
        return problemDetail;
    }

    /** Só traz {@code errors} quando a recusa vem de um campo da requisição. */
    private ProblemDetail domainProblem(HttpStatus status, String type, String title, DomainException ex) {
        ProblemDetail problemDetail = problem(status, type, title, ex.getMessage());
        ex.getField().ifPresent(field ->
                problemDetail.setProperty("errors", List.of(new FieldViolation(field, ex.getMessage()))));
        return problemDetail;
    }

    private ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(status, detail);
        problemDetail.setType(URI.create(TYPE_PREFIX + type));
        problemDetail.setTitle(title);
        problemDetail.setProperty("timestamp", now());
        return problemDetail;
    }

    private Instant now() {
        return Instant.now(clock);
    }

    /** Um {@code Pageable} só é validado quanto à ordenação, e o cliente conhece esse parâmetro como {@code sort}. */
    private static String fieldName(ParameterValidationResult result, MessageSourceResolvable error) {
        if (error instanceof FieldError fieldError) {
            return fieldError.getField();
        }
        MethodParameter parameter = result.getMethodParameter();
        return Pageable.class.isAssignableFrom(parameter.getParameterType()) ? "sort" : parameter.getParameterName();
    }

    /** Caminho da propriedade sem o nó do método (ex.: {@code schedule.date} vira {@code date}). */
    private static String fieldName(ConstraintViolation<?> violation) {
        Path path = violation.getPropertyPath();
        boolean methodViolation = path.iterator().next().getKind() == ElementKind.METHOD;
        return methodViolation ? path.toString().substring(path.toString().indexOf('.') + 1) : path.toString();
    }

    /** Caminho do campo no JSON (ex.: {@code items[0].done}). */
    private static String fieldName(MismatchedInputException ex) {
        return ex.getPath().stream()
                .map(node -> node.getPropertyName() == null ? "[" + node.getIndex() + "]" : "." + node.getPropertyName())
                .collect(Collectors.joining())
                .replaceFirst("^\\.", "");
    }

    /** A mensagem padrão do Spring para erro de conversão é em inglês e expõe classes internas. */
    private static String message(FieldError error) {
        return error.contains(TypeMismatchException.class)
                ? conversionMessage(error.unwrap(TypeMismatchException.class).getRequiredType())
                : error.getDefaultMessage();
    }

    /** Não repete o valor recebido; para enums, informa os valores aceitos. */
    private static String conversionMessage(Class<?> targetType) {
        return Optional.<Class<?>>ofNullable(targetType)
                .map(type -> (Object[]) type.getEnumConstants())
                .map(constants -> "valor inválido; valores aceitos: "
                        + Arrays.stream(constants).map(Object::toString).collect(Collectors.joining(", ")))
                .orElse("valor com formato inválido");
    }
}
