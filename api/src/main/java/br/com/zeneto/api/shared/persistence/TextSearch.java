package br.com.zeneto.api.shared.persistence;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import org.hibernate.query.criteria.HibernateCriteriaBuilder;
import org.springframework.data.jpa.domain.Specification;

/** Busca por texto nas listagens. */
public final class TextSearch {

    /** Função do banco que tira maiúsculas e acentos; os índices da busca usam a mesma (migrations V12 e V14). */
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
                normalized(builder, root.get(attribute)), normalized(builder, value(builder, pattern)), ESCAPE);
    }

    /** Compara o texto inteiro, sem diferenciar maiúsculas nem acentos. */
    public static <T> Specification<T> matches(String attribute, String text) {
        return (root, _, builder) -> builder.equal(
                normalized(builder, root.get(attribute)), normalized(builder, value(builder, text.trim())));
    }

    private static Expression<String> normalized(CriteriaBuilder builder, Expression<String> text) {
        return builder.function(NORMALIZE, String.class, text);
    }

    /** Envia o texto como parâmetro da consulta. */
    private static Expression<String> value(CriteriaBuilder builder, String text) {
        return ((HibernateCriteriaBuilder) builder).value(text);
    }
}
