package br.com.zeneto.api.shared.persistence;

import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Busca por texto nas listagens. */
public final class TextSearch {

    private static final char ESCAPE = '\\';

    private TextSearch() {
    }

    /**
     * Procura o trecho em qualquer posição, sem diferenciar maiúsculas e considerando acentos. Os curingas do
     * {@code LIKE} digitados por quem busca são tratados como texto comum.
     */
    public static <T> Specification<T> containsIgnoringCase(String attribute, String text) {
        String escaped = text.trim().toLowerCase(Locale.ROOT).replaceAll("[\\\\%_]", "\\\\$0");
        return (root, _, builder) ->
                builder.like(builder.lower(root.get(attribute)), "%" + escaped + "%", ESCAPE);
    }
}
