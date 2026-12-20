package br.com.zeneto.api.shared.persistence;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Ordenação determinística para listagens paginadas. */
public final class StableOrder {

    private StableOrder() {
    }

    /** Desempata pelo id: sem isso, registros com o mesmo valor poderiam se repetir ou sumir entre páginas. */
    public static Pageable of(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id")));
    }
}
