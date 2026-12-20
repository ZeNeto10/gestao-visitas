package br.com.zeneto.api.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Metadados da documentação OpenAPI (Swagger UI em {@code /swagger-ui.html}).
 *
 * <p>O esquema {@value #BEARER_AUTH} é aplicado globalmente; endpoints públicos
 * (ex.: login) devem anulá-lo com {@code @SecurityRequirements}.
 */
@Configuration(proxyBeanMethods = false)
@OpenAPIDefinition(
        info = @Info(
                title = "Gestão de Visitas API",
                version = "v1",
                description = "API REST para agendamento e execução de visitas de promotores a lojas, "
                        + "com check-in geolocalizado, checklist e check-out."),
        security = @SecurityRequirement(name = OpenApiConfig.BEARER_AUTH))
@SecurityScheme(
        name = OpenApiConfig.BEARER_AUTH,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Cole apenas o accessToken obtido em POST /api/v1/auth/login, sem o prefixo Bearer.")
public class OpenApiConfig {

    public static final String BEARER_AUTH = "bearerAuth";
}
