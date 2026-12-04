package com.project.online_platform.learning.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.learning.entity.LessonProgressEntity;

public interface LessonProgressRepository extends JpaRepository<LessonProgressEntity, UUID> {

    List<LessonProgressEntity> findByEnrolmentId(UUID enrolmentId);

    /** Rows [enrolmentId, lessonId] of every completed lesson of the given enrolments. */
    @Query("""
            select p.enrolmentId, p.lessonId
            from LessonProgressEntity p
            where p.enrolmentId in :enrolmentIds and p.completedAt is not null
            """)
    List<Object[]> findCompletedLessons(@Param("enrolmentIds") Collection<UUID> enrolmentIds);
}
