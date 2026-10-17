package com.project.online_platform.course.dto.response;
import java.util.List;

import org.springframework.data.domain.Page;


public record PageResponse<T>(List<T> contents, int page, int size, long totalElemetns, int totalPages)
{
    public static <T> PageResponse<T> of(Page<T> page)
    {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
        page.getTotalElements(), page.getTotalPages());
    }
}
