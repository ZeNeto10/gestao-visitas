package br.com.zeneto.api.user.repository;

import br.com.zeneto.api.shared.persistence.TextSearch;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import org.springframework.data.jpa.domain.Specification;

/** Filtros das listagens de usuários. */
public final class UserSpecifications {

    private UserSpecifications() {
    }

    public static Specification<User> roleIs(Role role) {
        return (root, _, builder) -> builder.equal(root.get("role"), role);
    }

    public static Specification<User> activeIs(boolean active) {
        return (root, _, builder) -> builder.equal(root.get("active"), active);
    }

    public static Specification<User> nameContains(String name) {
        return TextSearch.containsIgnoringCase("name", name);
    }
}
