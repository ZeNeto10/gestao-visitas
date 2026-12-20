package br.com.zeneto.api.config;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Impede que a aplicação suba sem um perfil explícito, o que poderia expor configuração de
 * desenvolvimento por engano.
 *
 * <p>Sem {@code Ordered}, executa depois do carregamento dos arquivos de configuração; assim, considera
 * também perfis ativados por eles. Registrado em {@code META-INF/spring.factories}.
 */
public class RequiredProfileEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.getActiveProfiles().length == 0) {
            throw new MissingActiveProfileException();
        }
    }

    static class MissingActiveProfileException extends RuntimeException {

        MissingActiveProfileException() {
            super("Nenhum perfil do Spring foi definido.");
        }
    }
}
