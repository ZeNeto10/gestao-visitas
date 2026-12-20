package br.com.zeneto.api.shared.web;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.JsonSchema;
import io.swagger.v3.oas.models.media.Schema;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.springdoc.core.customizers.GlobalOperationCustomizer;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.method.HandlerMethod;

/**
 * Deixa o OpenAPI fiel ao que a API responde, para que clientes gerados a partir dele tenham tipos corretos.
 *
 * <ul>
 *   <li>Respostas sempre trazem todos os campos, e os sem valor vêm nulos: todos são obrigatórios no contrato. Os
 *       campos das requisições seguem as validações de cada DTO.</li>
 *   <li>O springdoc descreve um objeto que pode ser nulo como se fosse sempre nulo.</li>
 *   <li>Ele também documenta o {@code ProblemDetail} pela classe Java, sem {@code timestamp} e {@code errors}.</li>
 *   <li>Cada operação tem um {@code operationId} estável, sem os sufixos que dependem da ordem de leitura.</li>
 * </ul>
 */
@Component
@SuppressWarnings({"rawtypes", "unchecked"}) // os modelos do Swagger usam Schema sem parâmetro de tipo
class ContractCustomizer implements OpenApiCustomizer, GlobalOperationCustomizer {

    private static final String REF_PREFIX = "#/components/schemas/";
    private static final String NULL_TYPE = "null";

    /** Ex.: {@code VisitController.findById} vira {@code visitFindById}. */
    @Override
    public Operation customize(Operation operation, HandlerMethod handler) {
        String feature = handler.getBeanType().getSimpleName().replace("Controller", "");
        return operation.operationId(
                StringUtils.uncapitalize(feature) + StringUtils.capitalize(handler.getMethod().getName()));
    }

    @Override
    public void customise(OpenAPI openApi) {
        Map<String, Schema> schemas = openApi.getComponents().getSchemas();
        schemas.put("ProblemDetail", problemDetail());
        schemas.put("FieldViolation", fieldViolation());
        schemas.values().forEach(ContractCustomizer::describeNullableObjects);
        for (String name : responseSchemas(openApi, schemas)) {
            Schema<?> schema = schemas.get(name);
            schema.setRequired(new ArrayList<>(schema.getProperties().keySet()));
        }
    }

    private static void describeNullableObjects(Schema<?> schema) {
        schema.getProperties().replaceAll((_, property) -> {
            boolean nullableObject = property.get$ref() != null && Set.of(NULL_TYPE).equals(property.getTypes());
            return !nullableObject ? property : new JsonSchema()
                    .description(property.getDescription())
                    .addOneOfItem(new JsonSchema().$ref(property.get$ref()))
                    .addOneOfItem(new JsonSchema().types(Set.of(NULL_TYPE)));
        });
    }

    /** Nomes dos esquemas usados nas respostas de sucesso, inclusive os aninhados. */
    private static Set<String> responseSchemas(OpenAPI openApi, Map<String, Schema> schemas) {
        Set<String> names = new TreeSet<>();
        openApi.getPaths().values().stream()
                .flatMap(path -> path.readOperations().stream())
                .flatMap(operation -> operation.getResponses().entrySet().stream())
                .filter(response -> response.getKey().startsWith("2") && response.getValue().getContent() != null)
                .flatMap(response -> response.getValue().getContent().values().stream())
                .forEach(content -> collect(content.getSchema(), schemas, names));
        return names;
    }

    private static void collect(Schema<?> schema, Map<String, Schema> schemas, Set<String> names) {
        if (schema.get$ref() != null) {
            String name = schema.get$ref().substring(REF_PREFIX.length());
            if (names.add(name)) {
                Map<String, Schema> properties = schemas.get(name).getProperties();
                properties.values().forEach(property -> collect(property, schemas, names));
            }
        }
        Stream.ofNullable(schema.getItems()).forEach(items -> collect(items, schemas, names));
        Stream.ofNullable(schema.getOneOf()).flatMap(List::stream).forEach(option -> collect(option, schemas, names));
    }

    private static Schema<?> problemDetail() {
        return object("Erro no formato RFC 7807/9457")
                .addProperty("type", string("Identificador estável do tipo de erro")
                        .format("uri").example("urn:gestao-visitas:problem:validation-error"))
                .addProperty("title", string("Resumo do tipo de erro"))
                .addProperty("status", new JsonSchema().types(Set.of("integer")).format("int32")
                        .description("Status HTTP"))
                .addProperty("detail", string("Mensagem para o usuário, em português"))
                .addProperty("instance", string("Caminho da requisição").format("uri-reference"))
                .addProperty("timestamp", string("Horário em UTC (ISO-8601)").format("date-time"))
                .addProperty("errors", new JsonSchema().types(Set.of("array"))
                        .items(new JsonSchema().$ref(REF_PREFIX + "FieldViolation"))
                        .description("Campos que causaram o erro; presente só em erros de validação e em "
                                + "recusas causadas por um campo"))
                .required(List.of("type", "title", "status", "detail", "instance", "timestamp"));
    }

    private static Schema<?> fieldViolation() {
        return object("Campo inválido ou recusado")
                .addProperty("field", string("Caminho do campo na requisição").example("checklist[0]"))
                .addProperty("message", string("Motivo, em português"))
                .required(List.of("field", "message"));
    }

    private static Schema<?> object(String description) {
        return new JsonSchema().types(Set.of("object")).description(description);
    }

    private static Schema<?> string(String description) {
        return new JsonSchema().types(Set.of("string")).description(description);
    }
}
