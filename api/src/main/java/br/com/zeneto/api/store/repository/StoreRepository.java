package br.com.zeneto.api.store.repository;

import br.com.zeneto.api.store.domain.Store;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface StoreRepository extends JpaRepository<Store, UUID>, JpaSpecificationExecutor<Store> {

    boolean existsByAddressIn(Collection<String> addresses);

    /** Bloqueia a loja para escrita até o fim da transação; espera agendamentos em andamento. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Store s WHERE s.id = :id")
    Optional<Store> findByIdForUpdate(UUID id);

    /** Impede que a loja mude até o fim da transação, sem impedir outros agendamentos. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("SELECT s FROM Store s WHERE s.id = :id")
    Optional<Store> findByIdForShare(UUID id);
}
