package com.project.online_platform.learning.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.learning.entity.LessonProgressEntity;

public interface LessonProgressRepository extends JpaRepository<LessonProgressEntity, UUID> {

    List<LessonProgressEntity> findByEnrolmentId(UUID enrolmentId);

    /** Rows [lessonId, number of learners who completed it] for one course. */
    @Query("""
            select p.lessonId, count(p)
            from LessonProgressEntity p, EnrolmentEntity e
            where p.enrolmentId = e.id and e.courseId = :courseId
              and p.status = com.project.online_platform.learning.entity.LessonProgressStatus.COMPLETED
            group by p.lessonId
            """)
    List<Object[]> countCompletionsByLesson(@Param("courseId") UUID courseId);
}
