package com.project.online_platform.learning.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.entity.EnrolmentEntity;

public interface EnrolmentRepository extends JpaRepository<EnrolmentEntity, UUID> {

    Optional<EnrolmentEntity> findByUserIdAndCourseId(UUID userId, UUID courseId);

    /** My Courses (FR-LRN-03): most recently studied first; never-opened courses by enrolment time. */
    @Query(value = """
            select e from EnrolmentEntity e
            where e.userId = :userId and e.status = :status
            order by coalesce(e.lastAccessedAt, e.enrolledAt) desc, e.id
            """,
            countQuery = "select count(e) from EnrolmentEntity e where e.userId = :userId and e.status = :status")
    Page<EnrolmentEntity> findMyCourses(@Param("userId") UUID userId, @Param("status") EnrolmentStatus status,
            Pageable pageable);

    // Two queries rather than "(:status is null or ...)": PostgreSQL cannot type a null parameter.
    @Query(value = """
            select e from EnrolmentEntity e where e.courseId = :courseId
            order by coalesce(e.lastAccessedAt, e.enrolledAt) desc, e.id
            """,
            countQuery = "select count(e) from EnrolmentEntity e where e.courseId = :courseId")
    Page<EnrolmentEntity> findByCourse(@Param("courseId") UUID courseId, Pageable pageable);

    @Query(value = """
            select e from EnrolmentEntity e where e.courseId = :courseId and e.status = :status
            order by coalesce(e.lastAccessedAt, e.enrolledAt) desc, e.id
            """,
            countQuery = "select count(e) from EnrolmentEntity e where e.courseId = :courseId and e.status = :status")
    Page<EnrolmentEntity> findByCourseAndStatus(@Param("courseId") UUID courseId,
            @Param("status") EnrolmentStatus status, Pageable pageable);

    /** Enrolments that count towards the average progress of a course (everything but DROPPED). */
    List<EnrolmentEntity> findByCourseIdAndStatusNot(UUID courseId, EnrolmentStatus status);

    @Query("""
            select e.userId from EnrolmentEntity e
            where e.courseId = :courseId and e.status <> com.project.online_platform.learning.EnrolmentStatus.DROPPED
            order by e.enrolledAt, e.id
            """)
    List<UUID> findEnrolledUserIds(@Param("courseId") UUID courseId);

    /** Rows [courseId, status, count] for all courses. */
    @Query("select e.courseId, e.status, count(e) from EnrolmentEntity e group by e.courseId, e.status")
    List<Object[]> countByStatusForAllCourses();

    @Query("select count(e) from EnrolmentEntity e where e.enrolledAt >= :from and e.enrolledAt <= :to")
    long countEnrolledBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(e) from EnrolmentEntity e where e.completedAt >= :from and e.completedAt <= :to")
    long countCompletedBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(distinct e.userId) from EnrolmentEntity e where e.lastAccessedAt >= :since")
    long countActiveLearnersSince(@Param("since") Instant since);
}
