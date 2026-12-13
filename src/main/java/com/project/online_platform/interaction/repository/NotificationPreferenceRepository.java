package com.project.online_platform.interaction.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreferenceEntity, UUID> {

    /**
     * Atomic upsert of a partial change. A {@code null} argument keeps the stored value, or takes the default when the
     * row does not exist yet. One statement, so two first PATCH requests of a new user cannot both pass an
     * "exists?" check and then collide on the primary key (a 500); the loser simply updates the winner's row.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO notification_preferences
                   (user_id, deadline_reminders, course_announcements, email_enabled, updated_at)
            VALUES (:userId,
                    COALESCE(CAST(:deadlineReminders AS boolean), TRUE),
                    COALESCE(CAST(:courseAnnouncements AS boolean), TRUE),
                    COALESCE(CAST(:emailEnabled AS boolean), FALSE),
                    CURRENT_TIMESTAMP)
            ON CONFLICT (user_id) DO UPDATE SET
                deadline_reminders   = COALESCE(CAST(:deadlineReminders AS boolean),
                                                notification_preferences.deadline_reminders),
                course_announcements = COALESCE(CAST(:courseAnnouncements AS boolean),
                                                notification_preferences.course_announcements),
                email_enabled        = COALESCE(CAST(:emailEnabled AS boolean),
                                                notification_preferences.email_enabled),
                updated_at           = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    void upsert(@Param("userId") UUID userId, @Param("deadlineReminders") Boolean deadlineReminders,
            @Param("courseAnnouncements") Boolean courseAnnouncements, @Param("emailEnabled") Boolean emailEnabled);
}
