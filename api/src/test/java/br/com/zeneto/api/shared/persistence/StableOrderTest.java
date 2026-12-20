package br.com.zeneto.api.shared.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

class StableOrderTest {

    @Test
    void shouldAppendIdAsTieBreakerKeepingPageAndSort() {
        assertThat(StableOrder.of(PageRequest.of(2, 10, Sort.by("name").descending())))
                .isEqualTo(PageRequest.of(2, 10, Sort.by("name").descending().and(Sort.by("id"))));
    }
}
