package com.project.online_platform.learning.dto.response;

import java.util.UUID;

import com.project.online_platform.learning.service.LessonState;

/**
 * What the lesson page needs from the Learning module (FR-LRN-05, FR-LRN-07). The materials themselves
 * (video URL, document) come from the Course module.
 */
public record LessonViewResponse(
        UUID courseId,
        UUID lessonId,
        String title,
        String type,
        Integer durationSeconds,
        LessonState state,
        Integer positionSeconds,
        Integer positionPercent,
        UUID previousLessonId,
        UUID nextLessonId) {
}
