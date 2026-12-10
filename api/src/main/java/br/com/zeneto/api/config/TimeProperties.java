package br.com.zeneto.api.config;

import jakarta.validation.constraints.NotNull;
import java.time.ZoneId;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuração de tempo da operação.
 *
 * @param zoneId fuso usado para regras baseadas em data local (ex.: {@code scheduledDate}).
 *               Timestamps continuam sempre em UTC ({@link java.time.Instant}).
 */
@Validated
@ConfigurationProperties(prefix = "app.time")
public record TimeProperties(@NotNull ZoneId zoneId) {
}
