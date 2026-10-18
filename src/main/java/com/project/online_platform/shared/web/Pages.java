package com.project.online_platform.shared.web;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

/** Paging convention (SRS 10.2, NFR-CRS-01): page is 0-based, size defaults to 20, at most 50. */
public final class Pages {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 50;

    private Pages() {
    }

    public static Pageable of(Integer page, Integer size) {
        int p = page == null || page < 0 ? 0 : page;
        int s = size == null || size < 1 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        return PageRequest.of(p, s);
    }
}
