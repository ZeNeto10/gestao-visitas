package br.com.zeneto.api.shared.persistence;

import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

/** Busca por texto nas listagens. */
public final class TextSearch {

    /** Função do banco que tira maiúsculas e acentos; os índices da busca usam a mesma (migration V12). */
    private static final String NORMALIZE = "search_text";
    private static final char ESCAPE = '\\';

    private TextSearch() {
    }

    /**
     * Procura o trecho em qualquer posição, sem diferenciar maiúsculas nem acentos. Os curingas do {@code LIKE}
     * digitados por quem busca são tratados como texto comum.
     */
    public static <T> Specification<T> contains(String attribute, String text) {
        String pattern = "%" + text.trim().replaceAll("[\\\\%_]", "\\\\$0") + "%";
        return (root, _, builder) -> builder.like(
                builder.function(NORMALIZE, String.class, root.get(attribute)),
                builder.function(NORMALIZE, String.class, ((HibernateCriteriaBuilder) builder).value(pattern)),
                ESCAPE);
    }
}
