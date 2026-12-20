package br.com.zeneto.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;

/** Sincroniza testes de concorrência pelo próprio banco, sem depender de pausas. */
public final class DatabaseLocks {

    private DatabaseLocks() {
    }

    /** Espera até outra transação ficar parada aguardando um bloqueio; falha após 10 segundos. */
    public static void awaitBlockedTransaction(JdbcTemplate jdbcTemplate) {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(10));
        while (Boolean.FALSE.equals(jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted)", Boolean.class))) {
            assertThat(Instant.now()).as("a outra transação deveria esperar por um bloqueio").isBefore(deadline);
            Thread.onSpinWait();
        }
    }
}
