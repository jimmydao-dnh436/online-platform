package com.project.online_platform.learning.dto.response;

import java.util.List;
import java.util.UUID;

import com.project.online_platform.learning.service.LessonState;

/** Course outline with the learner's state of every lesson (FR-LRN-04, FR-LRN-09). */
public record CourseOutlineResponse(
        UUID courseId,
        String courseTitle,
        ProgressResponse progress,
        List<ChapterOutline> chapters) {

    public record ChapterOutline(UUID chapterId, String title, int position, int completedLessons,
            int totalLessons, List<LessonOutline> lessons) {
    }

    public record LessonOutline(UUID lessonId, String title, String type, int position, Integer durationSeconds,
            LessonState state) {
    }
}
