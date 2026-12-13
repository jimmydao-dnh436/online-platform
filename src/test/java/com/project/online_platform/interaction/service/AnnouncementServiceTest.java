package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.interaction.dto.request.CreateAnnouncementRequest;
import com.project.online_platform.interaction.dto.response.AnnouncementResponse;
import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CourseAnnouncementRepository;
import com.project.online_platform.shared.error.ApiException;

/** UC-INT-05: course announcements (FR-INT-11). */
class AnnouncementServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");

    private final CourseAnnouncementRepository announcements = mock(CourseAnnouncementRepository.class);
    private final CourseApi courseApi = mock(CourseApi.class);
    private final DiscussionAccess access = mock(DiscussionAccess.class);
    private final EnrolmentRecipients recipients = mock(EnrolmentRecipients.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final AnnouncementService service = new AnnouncementService(announcements, courseApi, access,
            recipients, notifications, Clock.fixed(NOW, ZoneOffset.UTC));

    private final UUID courseId = UUID.randomUUID();
    private final UUID instructor = UUID.randomUUID();

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void publishingNotifiesEveryEnrolledLearner() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(recipients.ofCourse(courseId)).thenReturn(List.of(first, second));
        when(announcements.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AnnouncementResponse response = service.publish(instructor, courseId,
                new CreateAnnouncementRequest("  Midterm  ", "  Room 101  "));

        assertEquals("Midterm", response.title());
        assertEquals("Room 101", response.content());
        assertEquals(instructor, response.authorId());
        // One call with every recipient, so the notifications can be written as a single batch.
        verify(notifications).notifyCourseAnnouncement(eq(List.of(first, second)), any(CourseAnnouncementEntity.class));
    }

    @Test
    void onlyTheCourseTeamPublishes() {
        doThrow(InteractionErrors.notCourseManager()).when(access).requireCourseManager(instructor, courseId);

        assertCode("NOT_COURSE_TEAM", () -> service.publish(instructor, courseId,
                new CreateAnnouncementRequest("Title", "Content")));
    }

    @Test
    void learnersCanReadTheAnnouncements() {
        UUID learner = UUID.randomUUID();
        PageRequest pageable = PageRequest.of(0, 20);
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(new CourseRef(courseId, "Java", "PUBLISHED",
                instructor, "Teacher", null)));
        CourseAnnouncementEntity announcement = CourseAnnouncementEntity.publish(courseId, instructor, "Title",
                "Content", NOW);
        when(announcements.findByCourseIdOrderByCreatedAtDesc(courseId, pageable))
                .thenReturn(new PageImpl<>(List.of(announcement)));

        var page = service.list(learner, false, courseId, pageable);

        assertEquals(1, page.getTotalElements());
        assertEquals("Title", page.getContent().get(0).title());
        verify(access).requireParticipant(learner, false, courseId);
    }

    @Test
    void unknownCourseIsNotFound() {
        when(courseApi.findCourse(courseId)).thenReturn(Optional.empty());

        assertCode("COURSE_NOT_FOUND", () -> service.list(instructor, false, courseId, PageRequest.of(0, 20)));
    }
}
