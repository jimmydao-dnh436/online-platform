package com.project.online_platform.course.dto.response;

import java.util.List;
import java.util.UUID;

import com.project.online_platform.course.entity.ContentType;

/** Chapter of the instructor editor, including the material of its lessons. */
public record SectionResponse(
    UUID id,
    String title,
    String description,
    int position,
    List<LessonResponse> lessons
) {
    public record LessonResponse(
        UUID id,
        String title,
        String description,
        ContentType contentType,
        String contentUrl,
        String content,
        Integer durationSeconds,
        int position
    ) {
    }
}
