package br.com.zeneto.api.shared.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;

class RolesTest {

    @Test
    void shouldMatchOnlyListedRoles() {
        var authentication = new TestingAuthenticationToken("ana", null, "ROLE_SUPERVISOR");

        assertThat(Roles.hasAny(authentication, "ADMIN", "SUPERVISOR")).isTrue();
        assertThat(Roles.hasAny(authentication, "ADMIN")).isFalse();
        assertThat(Roles.hasAny(new TestingAuthenticationToken("ana", null), "ADMIN")).isFalse();
    }
}
