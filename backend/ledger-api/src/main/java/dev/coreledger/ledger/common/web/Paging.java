package dev.coreledger.ledger.common.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Builds safe page requests: negative pages become 0 and page size is capped so nobody can ask for a million rows. */
public final class Paging {

    public static final int MAX_SIZE = 100;

    private Paging() {}

    public static Pageable of(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_SIZE), sort);
    }
}
