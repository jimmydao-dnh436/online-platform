package com.project.online_platform.course.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.course.entity.Section;

public interface SectionRepository extends JpaRepository<Section, UUID> {

    List<Section> findByCourseIdOrderByPositionAsc(UUID courseId);

    Optional<Section> findByIdAndCourseId(UUID id, UUID courseId);

    long countByCourseId(UUID courseId);

    @Query("select coalesce(max(s.position), 0) from Section s where s.course.id = :courseId")
    int findMaxPosition(@Param("courseId") UUID courseId);
}
