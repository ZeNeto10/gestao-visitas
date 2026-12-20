package br.com.zeneto.api.user.seed;

import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import br.com.zeneto.api.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Usuários fictícios para desenvolvimento local (credenciais documentadas em api/README.md).
 *
 * <p>Idempotente: cria só os e-mails que ainda não existem e nunca altera usuários existentes.
 */
@Component
@Profile("dev & !prod")
public class DevUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DevUserSeeder.class);

    /** Senha pública, válida apenas no banco local descartável. */
    static final String PASSWORD = "Dev@12345";

    private static final List<SeedUser> USERS = List.of(
            new SeedUser("Alice Andrade", "admin@example.com", Role.ADMIN),
            new SeedUser("Bruno Barbosa", "supervisor1@example.com", Role.SUPERVISOR),
            new SeedUser("Camila Castro", "supervisor2@example.com", Role.SUPERVISOR),
            new SeedUser("Diego Dias", "promoter1@example.com", Role.PROMOTER),
            new SeedUser("Elisa Esteves", "promoter2@example.com", Role.PROMOTER),
            new SeedUser("Fabio Farias", "promoter3@example.com", Role.PROMOTER),
            new SeedUser("Gabriela Gomes", "promoter4@example.com", Role.PROMOTER),
            new SeedUser("Heitor Hora", "promoter5@example.com", Role.PROMOTER));

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public DevUserSeeder(UserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<SeedUser> missing = USERS.stream()
                .filter(user -> !userRepository.existsByEmail(user.email()))
                .toList();
        if (missing.isEmpty()) {
            return;
        }
        String passwordHash = passwordEncoder.encode(PASSWORD);
        Instant now = Instant.now(clock);
        userRepository.saveAll(missing.stream()
                .map(user -> User.create(user.name(), user.email(), passwordHash, user.role(), now))
                .toList());
        log.info("Seed de desenvolvimento: {} usuários criados", missing.size());
    }

    private record SeedUser(String name, String email, Role role) {
    }
}
