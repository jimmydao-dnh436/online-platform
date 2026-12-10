package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.project.online_platform.interaction.dto.request.CreateAnnouncementRequest;
import com.project.online_platform.interaction.dto.response.AnnouncementResponse;
import com.project.online_platform.support.PostgresIntegrationTest;

import jakarta.persistence.EntityManagerFactory;

/**
 * An announcement fans out one notification per learner inside the request. This checks on a real PostgreSQL that
 * the rows are stored and that Hibernate writes them as JDBC batches instead of one statement (plus one SELECT from
 * {@code merge()}) per learner.
 */
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "app.interaction.deadline-initial-delay-ms=86400000"})
class AnnouncementBatchPostgresTest extends PostgresIntegrationTest {

    private static final int LEARNERS = 120;

    @Autowired
    private AnnouncementService service;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
    @MockitoBean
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
    void announcementReachesEveryRecipientInBatchedInserts() {
        UUID instructor = data.user();
        UUID course = data.course(instructor);
        List<UUID> learners = data.users(LEARNERS);
        when(recipients.ofCourse(any())).thenReturn(learners);
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        AnnouncementResponse response = service.publish(instructor, course,
                new CreateAnnouncementRequest("Midterm", "Room 101"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM notifications WHERE type = 'COURSE_ANNOUNCEMENT' "
                + "AND reference_id = ?", Integer.class, response.id())).isEqualTo(LEARNERS);
        assertThat(jdbc.queryForObject("SELECT count(DISTINCT user_id) FROM notifications WHERE reference_id = ?",
                Integer.class, response.id())).isEqualTo(LEARNERS);
        assertThat(statistics.getEntityInsertCount()).isEqualTo(LEARNERS + 1);
        // Unbatched, Hibernate prepares one statement per row (and merge() adds a SELECT per row): 120+ statements.
        // With batch_size 50 the notifications need 3 batches and the announcement 1 statement.
        assertThat(statistics.getPrepareStatementCount())
                .as("prepared statements for %d notifications", LEARNERS).isLessThan(15);
    }
}
