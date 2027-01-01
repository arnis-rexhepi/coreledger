package dev.coreledger.ledger.common.web;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** A page of results with a small, stable JSON shape (Spring's own Page JSON is not meant to be an API). */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    /** Maps each row on its own. */
    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
        return ofAll(page, rows -> rows.stream().map(mapper).toList());
    }

    /** Maps all rows of the page in one go, for views that load related data in a single query. */
    public static <E, T> PageResponse<T> ofAll(Page<E> page, Function<List<E>, List<T>> mapper) {
        return new PageResponse<>(
                mapper.apply(page.getContent()),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
