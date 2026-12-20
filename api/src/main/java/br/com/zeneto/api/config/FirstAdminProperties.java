package br.com.zeneto.api.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Dados do primeiro ADMIN, usados só em {@code prod} e quando não existe nenhum.
 *
 * <p>Sem validação aqui de propósito: com um ADMIN já cadastrado, as variáveis podem e devem ser removidas.
 */
@ConfigurationProperties(prefix = "app.first-admin")
public record FirstAdminProperties(String name, String email, String password) {

    /** Omite os valores, para que a senha nunca chegue aos logs. */
    @Override
    public String toString() {
        return "FirstAdminProperties[***]";
    }
}
