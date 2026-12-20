package br.com.zeneto.api.shared.persistence;

import br.com.zeneto.api.shared.exception.PageOutOfRangeException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Ordenação determinística para listagens paginadas. */
public final class StableOrder {

    private StableOrder() {
    }

    /**
     * Desempata pelo id: sem isso, registros com o mesmo valor poderiam se repetir ou sumir entre páginas.
     *
     * @throws PageOutOfRangeException se a posição da página não couber em um {@code int}, limite do JPA
     */
    public static Pageable of(Pageable pageable) {
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            throw new PageOutOfRangeException();
        }
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by("id")));
    }
}
