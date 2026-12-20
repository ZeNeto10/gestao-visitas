package br.com.zeneto.api.user.repository;

import br.com.zeneto.api.user.domain.Role;
import br.com.zeneto.api.user.domain.User;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    /** @param email e-mail já normalizado ({@link User#normalizeEmail(String)}) */
    boolean existsByEmail(String email);

    boolean existsByRole(Role role);

    /** @param email e-mail já normalizado ({@link User#normalizeEmail(String)}) */
    Optional<User> findByEmail(String email);

    /** Bloqueia o usuário para escrita até o fim da transação; espera agendamentos em andamento. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForUpdate(UUID id);

    /** Impede que o usuário mude até o fim da transação, sem impedir que outras ações também o leiam assim. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT u FROM User u WHERE u.id = :id")
    Optional<User> findByIdForShare(UUID id);
}
