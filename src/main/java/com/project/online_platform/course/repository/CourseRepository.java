package com.project.online_platform.course.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;

public interface CourseRepository extends JpaRepository<Course, UUID>, JpaSpecificationExecutor<Course> {

    @EntityGraph(attributePaths = "category")
    Page<Course> findAll(Specification<Course> spec, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Optional<Course> findBySlugAndStatus(String slug, CourseStatus status);

    boolean existsBySlug(String slug);

    Optional<Course> findByIdAndInstructorId(UUID id, UUID instructorId);

    boolean existsByIdAndInstructorId(UUID id, UUID instructorId);
}
