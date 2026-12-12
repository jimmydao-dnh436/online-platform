package com.project.online_platform.learning.dto.response;

import java.util.UUID;

import com.project.online_platform.learning.service.LessonState;

/**
 * What the lesson page needs from the Learning module (FR-LRN-05, FR-LRN-07). The materials themselves
 * (video URL, document link, inline text) are owned by the Course module; they are read for this one lesson only,
 * after the study permission and the enrolment were checked, and they are not part of the outline, resume,
 * progress or sync responses.
 *
 * @param contentUrl link to the video or document; {@code null} when the instructor has not added one
 * @param content    inline text (TEXT lessons, or notes beside a document); {@code null} when there is none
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
        UUID nextLessonId,
        String contentUrl,
        String content) {
}
