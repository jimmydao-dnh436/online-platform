package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.EnrolmentSummary;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.user.UserApi;

/** Who receives announcements and deadline reminders: enrolled learners whose account is still active. */
class EnrolmentRecipientsTest {

    private final LearningApi learningApi = mock(LearningApi.class);
    private final UserApi userApi = mock(UserApi.class);
    private final EnrolmentRecipients recipients = new EnrolmentRecipients(learningApi, userApi);

    private final UUID courseId = UUID.randomUUID();

    private static EnrolmentSummary enrolment(UUID userId, UUID courseId, EnrolmentStatus status) {
        return new EnrolmentSummary(UUID.randomUUID(), userId, courseId, status, 0, 0, 0, Instant.EPOCH, null, null);
    }

    @Test
    void lockedAccountsAreDroppedAndTheOrderIsKept() {
        UUID active = UUID.randomUUID();
        UUID locked = UUID.randomUUID();
        UUID completed = UUID.randomUUID();
        when(learningApi.findCourseEnrolments(eq(courseId), eq(EnrolmentStatus.ACTIVE), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(enrolment(active, courseId, EnrolmentStatus.ACTIVE),
                        enrolment(locked, courseId, EnrolmentStatus.ACTIVE))));
        when(learningApi.findCourseEnrolments(eq(courseId), eq(EnrolmentStatus.COMPLETED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(enrolment(completed, courseId, EnrolmentStatus.COMPLETED))));
        when(userApi.activeUserIds(any())).thenReturn(Set.of(active, completed));

        assertThat(recipients.ofCourse(courseId)).containsExactly(active, completed);
    }

    @Test
    void aCourseWithoutEnrolmentsHasNoRecipients() {
        when(learningApi.findCourseEnrolments(eq(courseId), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(userApi.activeUserIds(any())).thenReturn(Set.of());

        assertThat(recipients.ofCourse(courseId)).isEmpty();
    }
}
