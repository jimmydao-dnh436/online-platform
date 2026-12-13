package com.project.online_platform.interaction.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.interaction.entity.DeadlineReminderEntity;

/**
 * CRUD of reminders. The hourly job does not use it: it claims rows through {@link DeadlineReminderClaims}.
 * <p>
 * Edits and deletes are single statements guarded by {@code reminded_at IS NULL}, not "load, check, save": the scan
 * marks a reminder as sent in its own transaction, so a check in Java could pass just before the scan commits and the
 * edit would then change a reminder that learners were already notified about.
 */
public interface DeadlineReminderRepository extends JpaRepository<DeadlineReminderEntity, UUID> {

    Page<DeadlineReminderEntity> findByCourseIdOrderByDueAtDesc(UUID courseId, Pageable pageable);

    Optional<DeadlineReminderEntity> findByIdAndCourseId(UUID id, UUID courseId);

    /** A null {@code title} or {@code dueAt} keeps the stored value. @return 1 when changed, 0 when missing or sent */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE deadline_reminders
               SET title  = COALESCE(CAST(:title AS varchar), title),
                   due_at = COALESCE(CAST(:dueAt AS timestamptz), due_at)
             WHERE id = :id AND course_id = :courseId AND reminded_at IS NULL
            """, nativeQuery = true)
    int updateIfNotSent(@Param("id") UUID id, @Param("courseId") UUID courseId, @Param("title") String title,
            @Param("dueAt") Instant dueAt);

    /** @return 1 when deleted, 0 when the reminder is missing or was already sent */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "DELETE FROM deadline_reminders WHERE id = :id AND course_id = :courseId AND reminded_at IS NULL",
            nativeQuery = true)
    int deleteIfNotSent(@Param("id") UUID id, @Param("courseId") UUID courseId);
}
