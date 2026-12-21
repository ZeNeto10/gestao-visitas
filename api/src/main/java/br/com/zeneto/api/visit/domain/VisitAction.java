package br.com.zeneto.api.visit.domain;

import br.com.zeneto.api.user.domain.Role;

/** Ação sobre uma visita, com o único perfil que pode executá-la (a mesma regra da configuração de segurança). */
public enum VisitAction {
    CHECK_IN(Role.PROMOTER),
    UPDATE_CHECKLIST(Role.PROMOTER),
    CHECK_OUT(Role.PROMOTER),
    CANCEL(Role.SUPERVISOR),
    MISS(Role.SUPERVISOR),
    CLOSE(Role.SUPERVISOR);

    private final Role performedBy;

    VisitAction(Role performedBy) {
        this.performedBy = performedBy;
    }

    public Role performedBy() {
        return performedBy;
    }
}
