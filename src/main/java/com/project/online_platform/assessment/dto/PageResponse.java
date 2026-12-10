package com.project.online_platform.assessment.dto;

import java.util.List;

import org.springframework.data.domain.Page;

public record PageResponse<T>(List<T> content, PageMetadata page) {

    public record PageMetadata(int size, int number, long totalElements, int totalPages) {
    }

    public static <T> PageResponse<T> from(Page<T> p) {
        return new PageResponse<>(
                p.getContent(),
                new PageMetadata(p.getSize(), p.getNumber(), p.getTotalElements(), p.getTotalPages()));
    }
}