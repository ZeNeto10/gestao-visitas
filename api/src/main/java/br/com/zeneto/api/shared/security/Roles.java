package br.com.zeneto.api.shared.security;

import java.util.Arrays;
import org.springframework.security.core.Authentication;

/** Consulta aos perfis do usuário autenticado, para respostas que variam conforme o perfil. */
public final class Roles {

    private Roles() {
    }

    /**
     * Liste quem pode, e não quem não pode: assim, um perfil novo nasce sem acesso.
     *
     * @param roles nomes dos perfis, sem o prefixo {@code ROLE_}
     */
    public static boolean hasAny(Authentication authentication, String... roles) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> Arrays.stream(roles)
                        .anyMatch(role -> ("ROLE_" + role).equals(authority.getAuthority())));
    }
}
