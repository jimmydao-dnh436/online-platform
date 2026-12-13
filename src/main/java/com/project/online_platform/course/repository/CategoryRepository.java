package com.project.online_platform.course.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;

import jakarta.persistence.LockModeType;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {

    List<CategoryEntity> findAllByStatusOrderByTitleAsc(CategoryStatus status);

    /** Administrator listing filtered by visibility; the caller supplies the sort. */
    Page<CategoryEntity> findAllByStatus(CategoryStatus status, Pageable pageable);

    boolean existsBySlug(String slug);

    /**
     * Loads a category with {@code SELECT ... FOR SHARE}. Used by the paths that assign a category to a course.
     * Many assigners can hold the share lock together, but none can overlap a visibility change, which takes
     * {@link #findByIdForUpdate}. So after a category becomes PRIVATE and commits, a later assigner reads PRIVATE and
     * is refused.
     * Go equivalent: {@code sync.RWMutex.RLock()} per category row, held until the transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from CategoryEntity c where c.id = :id")
    Optional<CategoryEntity> findByIdForShare(@Param("id") UUID id);

    /**
     * Loads a category with {@code SELECT ... FOR UPDATE}. Used when the visibility changes, so it waits for
     * in-flight assigners and blocks new ones until it commits (the write side of the lock above).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CategoryEntity c where c.id = :id")
    Optional<CategoryEntity> findByIdForUpdate(@Param("id") UUID id);
}
