package br.com.zeneto.api.user.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.zeneto.api.TestcontainersConfiguration;
import br.com.zeneto.api.shared.persistence.ConstraintViolations;
import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import jakarta.persistence.EntityManagerFactory;
import java.time.Instant;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class UserRepositoryIT {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeEach
    void cleanUp() {
        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldInsertNewUserWithoutPriorSelectAndGenerateUuidVersion7() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        User saved = userRepository.saveAndFlush(User.create("Ana Lima", "ana@example.com", "{bcrypt}hash",
                Role.ADMIN, Instant.parse("2026-12-09T15:00:00Z")));

        assertThat(statistics.getPrepareStatementCount())
                .as("apenas o INSERT, sem SELECT de merge antes")
                .isEqualTo(1);
        assertThat(statistics.getEntityInsertCount()).isEqualTo(1);
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getId().version()).isEqualTo(7);
    }

    @Test
    void shouldFindExistingEmailOnlyInNormalizedForm() {
        userRepository.saveAndFlush(User.create("Ana Lima", "Ana@Example.com", "{bcrypt}hash", Role.ADMIN,
                Instant.parse("2026-12-09T15:00:00Z")));

        assertThat(userRepository.existsByEmail("ana@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("outra@example.com")).isFalse();
    }

    @Test
    void shouldIdentifyUniqueEmailConstraintReportedByPostgres() {
        Instant now = Instant.parse("2026-12-09T15:00:00Z");
        userRepository.saveAndFlush(User.create("Ana", "ana@example.com", "{bcrypt}hash", Role.ADMIN, now));
        User duplicate = User.create("Outra Ana", "ana@example.com", "{bcrypt}hash", Role.ADMIN, now);

        assertThatThrownBy(() -> userRepository.saveAndFlush(duplicate))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class, ex ->
                        assertThat(ConstraintViolations.isViolationOf(ex, "uk_users_email")).isTrue());
    }
}
