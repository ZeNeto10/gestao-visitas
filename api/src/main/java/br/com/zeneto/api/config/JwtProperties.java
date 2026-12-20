package br.com.zeneto.api.config;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuração do token de acesso.
 *
 * @param expiration tempo de validade do token
 * @param privateKey chave privada RSA em PEM (PKCS#8); ignorada em {@code dev} e {@code test}, que geram a própria
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(@NotNull @DurationMin(minutes = 1) Duration expiration, String privateKey) {

    /** Omite a chave privada, para que ela nunca apareça em logs. */
    @Override
    public String toString() {
        return "JwtProperties[expiration=" + expiration + "]";
    }
}
