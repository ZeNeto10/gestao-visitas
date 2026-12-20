package br.com.zeneto.api.user.repository;

import br.com.zeneto.api.user.domain.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** @param email e-mail já normalizado ({@link User#normalizeEmail(String)}) */
    boolean existsByEmail(String email);

    /** @param email e-mail já normalizado ({@link User#normalizeEmail(String)}) */
    Optional<User> findByEmail(String email);
}
