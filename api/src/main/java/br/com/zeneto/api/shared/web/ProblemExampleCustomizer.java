package br.com.zeneto.api.shared.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.MediaType;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Completa os exemplos de erro da documentação OpenAPI no formato do {@link GlobalExceptionHandler}.
 *
 * <p>Nos controllers, o {@code @ExampleObject} traz só o que é próprio do endpoint ({@code detail} ou {@code errors});
 * {@code type}, {@code title}, {@code status}, {@code instance} e {@code timestamp} vêm daqui. Um valor informado no
 * controller prevalece. Erros sem particularidades, como o 401, dispensam exemplo no controller.
 */
@Component
class ProblemExampleCustomizer implements OpenApiCustomizer {

    private static final String SAMPLE_ID = "019b0a7e-5c1f-7cc2-9d3e-2f6a1b4c8d92";
    private static final String SAMPLE_TIMESTAMP = "2026-12-19T15:00:00Z";
    private static final JsonMapper JSON = new JsonMapper();

    private static final Map<String, Defaults> DEFAULTS_BY_STATUS = Map.of(
            "400", new Defaults("validation-error", "Dados inválidos", GlobalExceptionHandler.VALIDATION_DETAIL),
            "401", new Defaults("unauthenticated", "Não autenticado", GlobalExceptionHandler.UNAUTHENTICATED_DETAIL),
            "403", new Defaults("access-denied", "Acesso negado", GlobalExceptionHandler.ACCESS_DENIED_DETAIL),
            "404", new Defaults("resource-not-found", "Recurso não encontrado", null),
            "409", new Defaults("conflict", "Conflito", null),
            "422", new Defaults("business-rule-violation", "Regra de negócio violada", null),
            "429", new Defaults("too-many-requests", "Muitas requisições", null));

    @Override
    public void customise(OpenAPI openApi) {
        openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation ->
                operation.getResponses().forEach((status, response) -> {
                    Defaults defaults = DEFAULTS_BY_STATUS.get(status);
                    if (defaults != null) {
                        response.getContent().values()
                                .forEach(content -> content.setExample(complete(content, defaults, status, path)));
                    }
                })));
    }

    private static Map<String, Object> complete(MediaType content, Defaults defaults, String status, String path) {
        Map<String, Object> example = new LinkedHashMap<>();
        example.put("type", GlobalExceptionHandler.TYPE_PREFIX + defaults.type());
        example.put("title", defaults.title());
        example.put("status", Integer.parseInt(status));
        example.put("detail", defaults.detail());
        example.put("instance", path.replaceAll("\\{\\w+}", SAMPLE_ID));
        example.put("timestamp", SAMPLE_TIMESTAMP);
        if (content.getExample() != null) {
            example.putAll(JSON.readValue(content.getExample().toString(), new TypeReference<Map<String, Object>>() { }));
        }
        return example;
    }

    private record Defaults(String type, String title, String detail) {
    }
}
