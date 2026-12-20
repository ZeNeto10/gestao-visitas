package br.com.zeneto.api.store.repository;

import br.com.zeneto.api.store.domain.Store;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StoreRepository extends JpaRepository<Store, UUID> {
}
