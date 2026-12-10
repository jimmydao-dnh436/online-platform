package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.project.online_platform.interaction.dto.request.CreateAnnouncementRequest;
import com.project.online_platform.interaction.dto.response.AnnouncementResponse;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * A locked account must not receive announcements or reminders. Real users, enrolments and the real
 * {@code UserApi}/{@code LearningApi}: only the course-manager check is replaced.
 */
@TestPropertySource(properties = "app.interaction.deadline-initial-delay-ms=86400000")
class LockedRecipientsPostgresTest extends PostgresIntegrationTest {

    @Autowired
    private AnnouncementService announcements;
    @Autowired
    private EnrolmentRecipients recipients;
    @MockitoBean
    private DiscussionAccess access;

    private InteractionTestData data;

    @BeforeEach
    void clean() {
        data = new InteractionTestData(jdbc);
        data.cleanUp();
    }

    @AfterEach
    void cleanUp() {
        data.cleanUp();
    }

    @Test
    void lockedLearnersAreNotRecipientsAndTheAnnouncementStillReachesTheOthers() {
        UUID instructor = data.user();
        UUID course = data.course(instructor);
        UUID active = data.user();
        UUID locked = data.user();
        data.enrol(active, course);
        data.enrol(locked, course);
        data.lock(locked);

        assertThat(recipients.ofCourse(course)).containsExactly(active);

        AnnouncementResponse response = announcements.publish(instructor, course,
                new CreateAnnouncementRequest("Exam", "Friday"));
        List<UUID> notified = jdbc.queryForList("SELECT user_id FROM notifications WHERE reference_id = ?",
                UUID.class, response.id());
        assertThat(notified).containsExactly(active);
    }
}
