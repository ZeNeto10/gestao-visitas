package br.com.zeneto.api.store.dto;

/**
 * Filtros da listagem de lojas; todos opcionais e combináveis.
 *
 * @param active {@code null} equivale a {@code true}: por padrão, só lojas ativas são listadas
 */
public record StoreFilter(String city, String region, Boolean active) {
}
