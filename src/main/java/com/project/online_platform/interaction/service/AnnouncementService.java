package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.interaction.dto.request.CreateAnnouncementRequest;
import com.project.online_platform.interaction.dto.response.AnnouncementResponse;
import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CourseAnnouncementRepository;

import lombok.RequiredArgsConstructor;

/** UC-INT-05: course announcements (FR-INT-11). 
 * 
*/
@Service
@RequiredArgsConstructor 
@Transactional
public class AnnouncementService {

    private final CourseAnnouncementRepository announcements;
    private final CourseApi courseApi;
    private final DiscussionAccess access;
    private final EnrolmentRecipients recipients;
    private final NotificationService notifications;
    private final Clock clock;


    public AnnouncementResponse publish(UUID userId, UUID courseId, CreateAnnouncementRequest request) {
        access.requireCourseManager(userId, courseId);
        if (access.isHidden(courseId)) {
            throw InteractionErrors.noAnnouncementWhileHidden();
        }
        CourseAnnouncementEntity announcement = announcements.save(CourseAnnouncementEntity.publish(
                courseId, userId, request.title().trim(), request.content().trim(), clock.instant()));
        // One batched write for all recipients, in the same transaction as the announcement itself.
        notifications.notifyCourseAnnouncement(recipients.ofCourse(courseId), announcement);
        return AnnouncementResponse.from(announcement);
    }

    @Transactional(readOnly = true)
    public Page<AnnouncementResponse> list(UUID userId, boolean admin, UUID courseId, Pageable pageable) {
        if (courseApi.findCourse(courseId).isEmpty()) {
            throw InteractionErrors.courseNotFound(courseId);
        }
        access.requireParticipant(userId, admin, courseId);
        return announcements.findByCourseIdOrderByCreatedAtDesc(courseId, pageable)
                .map(AnnouncementResponse::from);
    }
}
