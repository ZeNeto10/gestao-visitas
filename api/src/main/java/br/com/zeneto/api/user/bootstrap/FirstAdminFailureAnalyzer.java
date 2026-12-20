package br.com.zeneto.api.user.bootstrap;

import br.com.zeneto.api.user.bootstrap.FirstAdminInitializer.FirstAdminException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/** Troca o stacktrace da falta do primeiro ADMIN por uma mensagem com a ação necessária. */
class FirstAdminFailureAnalyzer extends AbstractFailureAnalyzer<FirstAdminException> {

    static final String ACTION = """
            Defina as variáveis de ambiente do primeiro ADMIN e inicie a aplicação de novo:
              - ADMIN_NAME: nome completo
              - ADMIN_EMAIL: e-mail que ainda não esteja cadastrado
              - ADMIN_PASSWORD: senha com no mínimo 8 caracteres
            Depois de criado, remova as três: elas não são mais usadas.""";

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, FirstAdminException cause) {
        return new FailureAnalysis(cause.getMessage(), ACTION, cause);
    }
}
