package br.com.zeneto.api.store.repository;

import br.com.zeneto.api.store.domain.Store;
import java.util.Collection;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface StoreRepository extends JpaRepository<Store, UUID>, JpaSpecificationExecutor<Store> {

    boolean existsByAddressIn(Collection<String> addresses);
}
