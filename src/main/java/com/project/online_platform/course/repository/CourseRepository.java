package com.project.online_platform.course.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;

import jakarta.persistence.LockModeType;

public interface CourseRepository extends JpaRepository<Course, UUID>, JpaSpecificationExecutor<Course> {

    @EntityGraph(attributePaths = "category")
    Page<Course> findAll(Specification<Course> spec, Pageable pageable);

    @EntityGraph(attributePaths = "category")
    Optional<Course> findBySlugAndStatus(String slug, CourseStatus status);

    boolean existsBySlug(String slug);

    /**
     * Loads a course with {@code SELECT ... FOR UPDATE}: other writers of the same course wait until this
     * transaction ends. Deliberately no {@code @EntityGraph}: a join would also lock the category row and break the
     * lock order Course -> Category.
     * Go equivalent: {@code sync.Mutex.Lock()} per course row, released at commit or rollback.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> findByIdForUpdate(@Param("id") UUID id);

    /** {@code SELECT ... FOR SHARE}: waits for a writer holding the course lock and blocks new writers. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from Course c where c.id = :id")
    Optional<Course> findByIdForShare(@Param("id") UUID id);

    boolean existsByIdAndCategory_Status(UUID id, CategoryStatus status);

    Optional<Course> findByIdAndInstructorId(UUID id, UUID instructorId);

    boolean existsByIdAndInstructorId(UUID id, UUID instructorId);
}
