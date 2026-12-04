package com.project.online_platform.course.dto.response;

import java.util.List;

import org.springframework.data.domain.Page;

/** Paging convention of the API documents: {@code content} plus a {@code page} object. */
public record PageResponse<T>(List<T> content, PageMeta page) {

    public record PageMeta(int size, int number, long totalElements, int totalPages) {
    }

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(),
                new PageMeta(page.getSize(), page.getNumber(), page.getTotalElements(), page.getTotalPages()));
    }
}
