package br.com.zeneto.api.store.service;

import java.util.UUID;

/**
 * Cancela as visitas de uma loja desativada. Definida aqui e implementada em {@code visit}, para que lojas não
 * dependam de visitas (ADR 0002).
 */
public interface StoreVisitCanceler {

    /**
     * Exige uma transação em andamento, com a loja bloqueada para escrita.
     *
     * @return quantidade de visitas canceladas
     */
    int cancelFutureVisitsOfStore(UUID storeId);
}
