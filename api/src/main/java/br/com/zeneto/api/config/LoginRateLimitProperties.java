package br.com.zeneto.api.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Limite de senhas incorretas, no login e na troca de senha (ADR 0010).
 *
 * @param maxFailuresPerEmailAndIp falhas aceitas para o mesmo e-mail a partir do mesmo IP
 * @param maxFailuresPerIp falhas aceitas a partir do mesmo IP, somando todos os e-mails
 * @param window período em que as falhas são somadas, contado da primeira
 */
@Validated
@ConfigurationProperties(prefix = "app.security.login-rate-limit")
public record LoginRateLimitProperties(
        @Min(1) int maxFailuresPerEmailAndIp,
        @Min(1) int maxFailuresPerIp,
        @NotNull @DurationMin(seconds = 1) Duration window) {
}
