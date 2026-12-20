package br.com.zeneto.api.store.repository;

import br.com.zeneto.api.shared.persistence.TextSearch;
import br.com.zeneto.api.store.domain.Store;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Filtros da listagem de lojas. Cidade e região são comparadas por inteiro, sem diferenciar maiúsculas. */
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
        return equalsIgnoringCase("city", city);
    }

    public static Specification<Store> regionIs(String region) {
        return equalsIgnoringCase("region", region);
    }

    private static Specification<Store> equalsIgnoringCase(String attribute, String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return (root, _, builder) -> builder.equal(builder.lower(root.get(attribute)), normalized);
    }
}
