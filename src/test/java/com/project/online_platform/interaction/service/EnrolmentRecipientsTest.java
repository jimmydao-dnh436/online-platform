package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.user.UserApi;

/** Who receives announcements and deadline reminders: enrolled learners whose account is still active. */
class EnrolmentRecipientsTest {

    private final LearningApi learningApi = mock(LearningApi.class);
    private final UserApi userApi = mock(UserApi.class);
    private final EnrolmentRecipients recipients = new EnrolmentRecipients(learningApi, userApi);

    private final UUID courseId = UUID.randomUUID();

    @Test
    void lockedAccountsAreDroppedAndTheOrderIsKept() {
        UUID active = UUID.randomUUID();
        UUID locked = UUID.randomUUID();
        UUID completed = UUID.randomUUID();
        when(learningApi.findEnrolledUserIds(courseId)).thenReturn(List.of(active, locked, completed));
        when(userApi.activeUserIds(any())).thenReturn(Set.of(active, completed));

        assertThat(recipients.ofCourse(courseId)).containsExactly(active, completed);
    }

    @Test
    void everyLearnerOfALargeCourseIsARecipient() {
        List<UUID> learners = Stream.generate(UUID::randomUUID).limit(450).toList();
        when(learningApi.findEnrolledUserIds(courseId)).thenReturn(learners);
        when(userApi.activeUserIds(any())).thenReturn(Set.copyOf(learners));

        assertThat(recipients.ofCourse(courseId)).containsExactlyElementsOf(learners);
    }
}
