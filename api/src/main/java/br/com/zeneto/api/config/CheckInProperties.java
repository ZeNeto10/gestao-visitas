package br.com.zeneto.api.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuração do check-in.
 *
 * @param defaultRadiusMeters distância máxima até a loja, para lojas sem raio próprio; mesmos limites do raio da loja
 */
@Validated
@ConfigurationProperties(prefix = "app.check-in")
public record CheckInProperties(@Min(50) @Max(1000) int defaultRadiusMeters) {
}
