package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TimeConfigTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TimeConfig.class);

    @Test
    void shouldProvideClockInUtc() {
        contextRunner
                .withPropertyValues("app.time.zone-id=America/Sao_Paulo")
                .run(context -> assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneOffset.UTC));
    }

    @Test
    void shouldBindConfiguredOperationZoneId() {
        contextRunner
                .withPropertyValues("app.time.zone-id=America/Manaus")
                .run(context -> assertThat(context.getBean(ZoneId.class)).isEqualTo(ZoneId.of("America/Manaus")));
    }

    @Test
    void shouldFailStartupWhenOperationZoneIdIsMissing() {
        contextRunner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void shouldFailStartupWhenOperationZoneIdIsInvalid() {
        contextRunner
                .withPropertyValues("app.time.zone-id=Invalid/Zone")
                .run(context -> assertThat(context).hasFailed());
    }
}
