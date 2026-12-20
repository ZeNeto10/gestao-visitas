package br.com.zeneto.api.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.zeneto.api.config.RequiredProfileEnvironmentPostProcessor.MissingActiveProfileException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

@ExtendWith(OutputCaptureExtension.class)
class RequiredProfileTest {

    @Test
    void shouldFailStartupWithClearMessageWhenNoProfileIsActive(CapturedOutput output) {
        assertThatThrownBy(() -> run("")).isInstanceOf(MissingActiveProfileException.class);

        assertThat(output)
                .contains("APPLICATION FAILED TO START")
                .contains("Nenhum perfil do Spring foi definido.")
                .contains("-Dspring-boot.run.profiles=dev")
                .contains("SPRING_PROFILES_ACTIVE=prod");
    }

    @Test
    void shouldStartWhenProfileIsActive() {
        try (ConfigurableApplicationContext context = run("test")) {
            assertThat(context.isActive()).isTrue();
        }
    }

    /** Contexto vazio: exercita só a preparação do ambiente, sem banco nem servidor web. */
    private static ConfigurableApplicationContext run(String profiles) {
        SpringApplication application = new SpringApplication(EmptyConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        return application.run("--spring.profiles.active=" + profiles);
    }

    static class EmptyConfig {
    }
}
