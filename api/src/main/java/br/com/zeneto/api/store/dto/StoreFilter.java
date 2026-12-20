package br.com.zeneto.api.store.dto;

/**
 * Filtros da listagem de lojas; todos opcionais e combináveis.
 *
 * @param name   trecho do nome; cidade e região, ao contrário, são comparadas por inteiro
 * @param active {@code null} equivale a {@code true}: por padrão, só lojas ativas são listadas
 */
public record StoreFilter(String name, String city, String region, Boolean active) {
}
