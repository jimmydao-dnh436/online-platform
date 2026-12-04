package com.project.online_platform.course.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.course.entity.Lesson;

public interface LessonRepository extends JpaRepository<Lesson, UUID> {

    List<Lesson> findBySectionIdOrderByPositionAsc(UUID sectionId);

    Optional<Lesson> findByIdAndSectionId(UUID id, UUID sectionId);

    long countBySectionId(UUID sectionId);

    @Query("select coalesce(max(l.position), 0) from Lesson l where l.section.id = :sectionId")
    int findMaxPosition(@Param("sectionId") UUID sectionId);

    /** Every lesson of a course in chapter order, then lesson order. */
    @Query("""
            select l from Lesson l
            join fetch l.section s
            where s.course.id = :courseId
            order by s.position asc, l.position asc
            """)
    List<Lesson> findForCourse(@Param("courseId") UUID courseId);

    @Query("""
            select count(l) from Lesson l
            where l.section.course.id = :courseId
              and ((l.contentUrl is not null and l.contentUrl <> '')
                or (l.content is not null and l.content <> ''))
            """)
    long countWithMaterialByCourseId(@Param("courseId") UUID courseId);

    @Override
    @EntityGraph(attributePaths = {"section", "section.course"})
    List<Lesson> findAllById(Iterable<UUID> ids);
}
