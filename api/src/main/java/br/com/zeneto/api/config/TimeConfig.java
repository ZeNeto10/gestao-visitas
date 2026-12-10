package br.com.zeneto.api.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Expõe um {@link Clock} em UTC para injeção nos services (determinismo nos testes)
 * e o {@link ZoneId} configurável da operação.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TimeProperties.class)
public class TimeConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    ZoneId operationZoneId(TimeProperties timeProperties) {
        return timeProperties.zoneId();
    }
}
