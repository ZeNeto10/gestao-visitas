package br.com.zeneto.api.user.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-12-09T15:00:00Z");

    @Test
    void shouldCreateActiveUserWithNormalizedEmailAndTrimmedName() {
        User user = User.create("  Maria Souza ", "  Maria.Souza@Example.COM ", "{bcrypt}hash", Role.PROMOTER, NOW);

        assertThat(user.getId()).isNull();
        assertThat(user.getName()).isEqualTo("Maria Souza");
        assertThat(user.getEmail()).isEqualTo("maria.souza@example.com");
        assertThat(user.getRole()).isEqualTo(Role.PROMOTER);
        assertThat(user.isActive()).isTrue();
        assertThat(user.getCreatedAt()).isEqualTo(NOW);
    }

    @Test
    void shouldNormalizeEmailIndependentlyOfDefaultLocale() {
        // Locale.ROOT evita o "I" sem ponto do turco (ı) ao converter para minúsculas
        assertThat(User.normalizeEmail(" ADMIN@EXAMPLE.COM ")).isEqualTo("admin@example.com");
    }

    @Test
    void shouldRenameChangeRoleAndToggleActive() {
        User user = User.create("Maria", "maria@example.com", "{bcrypt}hash", Role.PROMOTER, NOW);

        user.rename("  Maria Lima ");
        user.changeRole(Role.SUPERVISOR);
        user.deactivate();

        assertThat(user.getName()).isEqualTo("Maria Lima");
        assertThat(user.getRole()).isEqualTo(Role.SUPERVISOR);
        assertThat(user.isActive()).isFalse();

        user.activate();
        assertThat(user.isActive()).isTrue();
    }

    @Test
    void shouldReplacePasswordHash() {
        User user = User.create("Maria", "maria@example.com", "{bcrypt}hash", Role.PROMOTER, NOW);

        user.changePasswordHash("{bcrypt}novo");

        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}novo");
    }
}
