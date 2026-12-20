package br.com.zeneto.api.config;

import br.com.zeneto.api.config.RequiredProfileEnvironmentPostProcessor.MissingActiveProfileException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Troca o stacktrace da falta de perfil por uma mensagem com a ação necessária. */
public class MissingActiveProfileFailureAnalyzer extends AbstractFailureAnalyzer<MissingActiveProfileException> {

    static final String ACTION = """
            Informe o perfil explicitamente:
              - Desenvolvimento: ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
              - Produção: variável de ambiente SPRING_PROFILES_ACTIVE=prod""";

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MissingActiveProfileException cause) {
        return new FailureAnalysis(cause.getMessage(), ACTION, cause);
    }
}
