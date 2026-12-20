package br.com.zeneto.api.store.repository;

import br.com.zeneto.api.shared.persistence.TextSearch;
import br.com.zeneto.api.store.domain.Store;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filtros da listagem de lojas. O nome aceita um trecho; cidade e região são comparadas por inteiro. Nenhum
 * diferencia maiúsculas nem acentos.
 */
public final class StoreSpecifications {

    private StoreSpecifications() {
    }

    public static Specification<Store> activeIs(boolean active) {
        return (root, _, builder) -> builder.equal(root.get("active"), active);
    }

    public static Specification<Store> nameContains(String name) {
        return TextSearch.contains("name", name);
    }

    public static Specification<Store> cityIs(String city) {
        return TextSearch.matches("city", city);
    }

    public static Specification<Store> regionIs(String region) {
        return TextSearch.matches("region", region);
    }
}
