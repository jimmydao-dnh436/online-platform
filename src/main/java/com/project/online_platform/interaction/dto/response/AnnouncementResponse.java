package com.project.online_platform.interaction.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;

public record AnnouncementResponse(
        UUID id,
        UUID courseId,
        UUID authorId,
        String title,
        String content,
        Instant createdAt) {

    public static AnnouncementResponse from(CourseAnnouncementEntity announcement) {
        return new AnnouncementResponse(announcement.getId(), announcement.getCourseId(),
                announcement.getAuthorId(), announcement.getTitle(), announcement.getContent(),
                announcement.getCreatedAt());
    }
}
