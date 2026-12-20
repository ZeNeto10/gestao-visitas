package br.com.zeneto.api.shared.web;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.zeneto.api.shared.exception.BusinessRuleException;
import br.com.zeneto.api.shared.exception.ConflictException;
import br.com.zeneto.api.shared.exception.ResourceNotFoundException;
import br.com.zeneto.api.shared.validation.SortableBy;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Payload;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.data.core.TypeInformation;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.ServletWebRequest;

@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:00:00Z");
    private static final String TIMESTAMP = "2026-12-09T15:00:00Z";
    private static final ValidatorFactory VALIDATOR_FACTORY = Validation.buildDefaultValidatorFactory();

    private final MockMvcTester mvc = MockMvcTester.create(MockMvcBuilders
            .standaloneSetup(new FakeController())
            .setControllerAdvice(handlerWithMessages())
            .setValidator(springValidator())
            .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
            .build());

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATOR_FACTORY.close();
    }

    // ---------------------------------------------------------------- 400

    @Test
    void shouldReturnBadRequestListingInvalidFieldsWhenRequestBodyIsInvalid() {
        MvcTestResult result = mvc.post().uri("/fake/body")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \" \", \"quantity\": 0}")
                .exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "validation-error", "Dados inválidos",
                GlobalExceptionHandler.VALIDATION_DETAIL);
        assertThat(result).bodyJson().extractingPath("$.errors").asArray().hasSize(2);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("name");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo("O nome é obrigatório");
        assertThat(result).bodyJson().extractingPath("$.errors[1].field").isEqualTo("quantity");
        assertThat(result).bodyJson().extractingPath("$.errors[1].message")
                .isEqualTo("A quantidade deve ser no mínimo 1");
    }

    @Test
    void shouldReturnBadRequestListingInvalidParametersWhenRequestParamIsInvalid() {
        MvcTestResult result = mvc.get().uri("/fake/param").param("size", "0").exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "validation-error", "Dados inválidos",
                GlobalExceptionHandler.VALIDATION_DETAIL);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("size");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("O tamanho deve ser no mínimo 1");
    }

    @Test
    void shouldReturnBadRequestListingInvalidFieldsWhenConstraintViolationIsThrown() {
        MvcTestResult result = mvc.get().uri("/fake/constraint-violation").exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "validation-error", "Dados inválidos",
                GlobalExceptionHandler.VALIDATION_DETAIL);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("storeName");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("O nome da loja é obrigatório");
    }

    @Test
    void shouldReturnBadRequestListingSortFieldWhenSortPropertyDoesNotExist() {
        MvcTestResult result = mvc.get().uri("/fake/invalid-sort").exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "validation-error", "Dados inválidos",
                GlobalExceptionHandler.VALIDATION_DETAIL);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("sort");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message")
                .isEqualTo("propriedade de ordenação inválida: foo");
    }

    @Test
    void shouldReturnBadRequestInPortugueseWhenPathVariableHasInvalidType() {
        MvcTestResult result = mvc.get().uri("/fake/uuid/abc").exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "invalid-parameter", "Parâmetro inválido",
                "O valor 'abc' é inválido para o parâmetro 'id'.");
    }

    @Test
    void shouldReturnBadRequestInPortugueseWhenRequiredParameterIsMissing() {
        MvcTestResult result = mvc.get().uri("/fake/param").exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "missing-parameter", "Parâmetro obrigatório ausente",
                "O parâmetro obrigatório 'size' não foi informado.");
    }

    @Test
    void shouldReturnUnsupportedMediaTypeInPortugueseWhenContentTypeIsNotJson() {
        MvcTestResult result = mvc.post().uri("/fake/body")
                .contentType(MediaType.TEXT_PLAIN)
                .content("texto")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
        assertThat(result).bodyJson().extractingPath("$.type")
                .isEqualTo(GlobalExceptionHandler.TYPE_PREFIX + "unsupported-media-type");
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Tipo de conteúdo não suportado");
        assertThat(result).bodyJson().extractingPath("$.detail").asString()
                .startsWith("O tipo de conteúdo text/plain não é suportado.");
        assertThat(result).bodyJson().extractingPath("$.timestamp").isEqualTo(TIMESTAMP);
    }

    @Test
    void shouldReturnBadRequestWhenRequestBodyIsMalformed() {
        MvcTestResult result = mvc.post().uri("/fake/body")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": ")
                .exchange();

        assertProblem(result, HttpStatus.BAD_REQUEST, "malformed-request", "Requisição malformada",
                GlobalExceptionHandler.MALFORMED_BODY_DETAIL);
    }

    @Test
    void shouldReportFieldPathAndAcceptedValuesWhenJsonValueCannotBeConverted() {
        assertConversionError("{\"items\": [{\"unit\": \"BOX\"}, {\"unit\": \"CHEFE\"}]}", "items[1].unit",
                "valor inválido; valores aceitos: BOX, PIECE");
        assertConversionError("{\"quantity\": \"dez\"}", "quantity", "valor com formato inválido");
    }

    @Test
    void shouldReturnMalformedRequestWhenJsonRootHasWrongType() {
        MvcTestResult result = postBody("[]");

        assertProblem(result, HttpStatus.BAD_REQUEST, "malformed-request", "Requisição malformada",
                GlobalExceptionHandler.MALFORMED_BODY_DETAIL);
    }

    @Test
    void shouldListFieldAndSortErrorsWhenBodyAndPageableAreValidatedTogether() {
        MvcTestResult result = mvc.post().uri("/fake/mixed").param("sort", "secret")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"\", \"quantity\": 1}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly("name", "sort");
        assertThat(result).bodyJson().extractingPath("$.errors[1].message")
                .isEqualTo("ordenação permitida somente por: [name]");
    }

    @Test
    void shouldReportObjectNameWhenConstraintAppliesToWholeObject() {
        MvcTestResult result = mvc.post().uri("/fake/period")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"start\": 2, \"end\": 1}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("fakePeriod");
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo("O período é inválido");
    }

    @Test
    void shouldKeepPropertyPathWhenBeanViolationIsThrownOutsideMethodValidation() {
        MvcTestResult result = mvc.get().uri("/fake/bean-violation").exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("name");
    }

    // ---------------------------------------------------------------- 404 / 409 / 422

    @Test
    void shouldReturnNotFoundWhenResourceDoesNotExist() {
        MvcTestResult result = mvc.get().uri("/fake/not-found").exchange();

        assertProblem(result, HttpStatus.NOT_FOUND, "resource-not-found", "Recurso não encontrado",
                "Loja não encontrada");
        assertThat(result).bodyJson().extractingPath("$.instance").isEqualTo("/fake/not-found");
    }

    @Test
    void shouldReturnConflictWhenConflictExceptionIsThrown() {
        MvcTestResult result = mvc.get().uri("/fake/conflict").exchange();

        assertProblem(result, HttpStatus.CONFLICT, "conflict", "Conflito", "E-mail já cadastrado");
    }

    @Test
    void shouldReturnConflictWhenOptimisticLockingFails() {
        MvcTestResult result = mvc.get().uri("/fake/optimistic-lock").exchange();

        assertProblem(result, HttpStatus.CONFLICT, "concurrent-update", "Conflito de atualização concorrente",
                GlobalExceptionHandler.OPTIMISTIC_LOCK_DETAIL);
    }

    @Test
    void shouldReturnUnprocessableContentWhenBusinessRuleIsViolated() {
        MvcTestResult result = mvc.get().uri("/fake/business-rule").exchange();

        assertProblem(result, HttpStatus.UNPROCESSABLE_CONTENT, "business-rule-violation",
                "Regra de negócio violada", "Transição de status inválida: COMPLETED -> SCHEDULED");
    }

    @ParameterizedTest
    @CsvSource({"not-found, 404", "conflict, 409", "business-rule, 422"})
    void shouldListFieldOnlyWhenItCausedTheRefusal(String path, int status) {
        MvcTestResult withField = mvc.get().uri("/fake/" + path + "/field").exchange();
        MvcTestResult withoutField = mvc.get().uri("/fake/" + path).exchange();

        assertThat(withField).hasStatus(status).bodyJson().isLenientlyEqualTo("""
                {"detail": "Motivo", "errors": [{"field": "storeId", "message": "Motivo"}]}""");
        assertThat(withoutField).hasStatus(status).bodyJson().doesNotHavePath("$.errors");
    }

    // ---------------------------------------------------------------- 500 e classe base

    @Test
    void shouldReturnGenericInternalErrorWithoutLeakingDetailsWhenUnexpectedExceptionOccurs(CapturedOutput output) {
        MvcTestResult result = mvc.get().uri("/fake/unexpected").exchange();

        assertProblem(result, HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Erro interno",
                GlobalExceptionHandler.INTERNAL_ERROR_DETAIL);
        assertThat(result).bodyText()
                .doesNotContain("senha-secreta")
                .doesNotContain("IllegalStateException")
                .doesNotContain("at br.com.zeneto");
        assertThat(output)
                .contains("Erro inesperado ao processar a requisição")
                .contains("java.lang.IllegalStateException");
    }

    @Test
    void shouldTranslateMethodNotAllowedAndAddTimestampAndInstanceToProblemsHandledByBaseClass() {
        MvcTestResult result = mvc.delete().uri("/fake/not-found").exchange();

        assertThat(result).hasStatus(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(result).bodyJson().extractingPath("$.type")
                .isEqualTo(GlobalExceptionHandler.TYPE_PREFIX + "method-not-allowed");
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Método não permitido");
        assertThat(result).bodyJson().extractingPath("$.detail").asString()
                .startsWith("O método DELETE não é suportado para este recurso.");
        assertThat(result).bodyJson().extractingPath("$.timestamp").isEqualTo(TIMESTAMP);
        assertThat(result).bodyJson().extractingPath("$.instance").isEqualTo("/fake/not-found");
    }

    @Test
    void shouldNotWriteBodyWhenResponseIsAlreadyCommitted() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setCommitted(true);

        assertThat(handlerWithMessages().handleExceptionInternal(new IllegalStateException(), null,
                new HttpHeaders(), HttpStatus.BAD_REQUEST,
                new ServletWebRequest(new MockHttpServletRequest(), response))).isNull();
    }

    @Test
    void shouldLeaveBodyUntouchedWhenItIsNotAProblemDetail() {
        ResponseEntity<Object> response = handlerWithMessages().handleExceptionInternal(new IllegalStateException(),
                "corpo", new HttpHeaders(), HttpStatus.BAD_REQUEST,
                new ServletWebRequest(new MockHttpServletRequest(), new MockHttpServletResponse()));

        assertThat(response.getBody()).isEqualTo("corpo");
    }

    // ---------------------------------------------------------------- apoio

    private MvcTestResult postBody(String json) {
        return mvc.post().uri("/fake/body").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private void assertConversionError(String json, String field, String message) {
        MvcTestResult result = postBody(json);

        assertProblem(result, HttpStatus.BAD_REQUEST, "validation-error", "Dados inválidos",
                GlobalExceptionHandler.VALIDATION_DETAIL);
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo(field);
        assertThat(result).bodyJson().extractingPath("$.errors[0].message").isEqualTo(message);
    }

    private static void assertProblem(MvcTestResult result, HttpStatus status, String type, String title,
            String detail) {
        assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo(GlobalExceptionHandler.TYPE_PREFIX + type);
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo(title);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(status.value());
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(detail);
        assertThat(result).bodyJson().extractingPath("$.timestamp").isEqualTo(TIMESTAMP);
    }

    /** Mesmo messages.properties carregado pelo Spring Boot em runtime. */
    private static GlobalExceptionHandler handlerWithMessages() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(Clock.fixed(NOW, ZoneOffset.UTC));
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("messages");
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
        handler.setMessageSource(messageSource);
        return handler;
    }

    private static LocalValidatorFactoryBean springValidator() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        return validator;
    }

    record FakePayload(
            @NotBlank(message = "O nome é obrigatório") String name,
            @NotNull @Min(value = 1, message = "A quantidade deve ser no mínimo 1") Integer quantity,
            List<FakeItem> items) {
    }

    record FakeItem(FakeUnit unit) {
    }

    enum FakeUnit {
        BOX,
        PIECE
    }

    @ValidPeriod
    record FakePeriod(int start, int end) {
    }

    @Constraint(validatedBy = ValidPeriodValidator.class)
    @Target(ElementType.TYPE)
    @Retention(RetentionPolicy.RUNTIME)
    @interface ValidPeriod {

        String message() default "O período é inválido";

        Class<?>[] groups() default {};

        Class<? extends Payload>[] payload() default {};
    }

    public static class ValidPeriodValidator implements ConstraintValidator<ValidPeriod, FakePeriod> {

        @Override
        public boolean isValid(FakePeriod period, ConstraintValidatorContext context) {
            return period.start() <= period.end();
        }
    }

    static class FakeService {

        void schedule(@NotBlank(message = "O nome da loja é obrigatório") String storeName) {
            // apenas alvo de validação de parâmetros
        }
    }

    @RestController
    @RequestMapping("/fake")
    static class FakeController {

        @PostMapping("/body")
        void body(@Valid @RequestBody FakePayload payload) {
            // corpo validado pelo framework
        }

        @PostMapping("/mixed")
        void mixed(@Valid @RequestBody FakePayload payload, @SortableBy("name") Pageable pageable) {
            // corpo e ordenação validados pelo framework
        }

        @PostMapping("/period")
        void period(@Valid @RequestBody FakePeriod period) {
            // corpo validado pelo framework
        }

        @GetMapping("/bean-violation")
        void beanViolation() {
            throw new ConstraintViolationException(
                    VALIDATOR_FACTORY.getValidator().validate(new FakePayload("", 1, List.of())));
        }

        @GetMapping("/param")
        void param(@RequestParam @Min(value = 1, message = "O tamanho deve ser no mínimo 1") int size) {
            // parâmetro validado pelo framework
        }

        @GetMapping("/constraint-violation")
        void constraintViolation() throws NoSuchMethodException {
            Validator validator = VALIDATOR_FACTORY.getValidator();
            Method method = FakeService.class.getDeclaredMethod("schedule", String.class);
            var violations = validator.forExecutables()
                    .validateParameters(new FakeService(), method, new Object[] {""});
            throw new ConstraintViolationException(violations);
        }

        @GetMapping("/invalid-sort")
        void invalidSort() {
            throw new PropertyReferenceException("foo", TypeInformation.of(FakePayload.class), List.of());
        }

        @GetMapping("/uuid/{id}")
        void uuid(@PathVariable UUID id) {
            // conversão do path feita pelo framework
        }

        @GetMapping("/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Loja não encontrada");
        }

        @GetMapping("/conflict")
        void conflict() {
            throw new ConflictException("E-mail já cadastrado");
        }

        @GetMapping("/optimistic-lock")
        void optimisticLock() {
            throw new ObjectOptimisticLockingFailureException("Visit", 1L);
        }

        @GetMapping("/business-rule")
        void businessRule() {
            throw new BusinessRuleException("Transição de status inválida: COMPLETED -> SCHEDULED");
        }

        @GetMapping("/not-found/field")
        void notFoundField() {
            throw new ResourceNotFoundException("storeId", "Motivo");
        }

        @GetMapping("/conflict/field")
        void conflictField() {
            throw new ConflictException("storeId", "Motivo");
        }

        @GetMapping("/business-rule/field")
        void businessRuleField() {
            throw new BusinessRuleException("storeId", "Motivo");
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("falha ao conectar com senha-secreta");
        }
    }
}
