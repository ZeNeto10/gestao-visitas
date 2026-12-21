package br.com.zeneto.api.visit.domain;

import br.com.zeneto.api.user.domain.Role;
import java.util.UUID;

/**
 * Quem consulta ou altera uma visita, com o perfil do token.
 *
 * @param id id do usuário autenticado
 */
public record Viewer(UUID id, Role role) {

    public static Viewer promoter(UUID id) {
        return new Viewer(id, Role.PROMOTER);
    }

    public static Viewer supervisor(UUID id) {
        return new Viewer(id, Role.SUPERVISOR);
    }

    /** ADMIN e SUPERVISOR veem todas as visitas; o PROMOTER, só as próprias. */
    public boolean canViewAll() {
        return role == Role.ADMIN || role == Role.SUPERVISOR;
    }
}
