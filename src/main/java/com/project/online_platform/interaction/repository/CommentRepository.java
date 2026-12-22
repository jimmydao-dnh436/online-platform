package com.project.online_platform.interaction.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.CommentStatus;

import jakarta.persistence.LockModeType;

public interface CommentRepository extends JpaRepository<CommentEntity, UUID> {

    Page<CommentEntity> findByLessonIdAndParentIdIsNullAndStatusOrderByCreatedAtAsc(UUID lessonId,
            CommentStatus status, Pageable pageable);

    List<CommentEntity> findByParentIdInAndStatusOrderByCreatedAtAsc(Collection<UUID> parentIds,
            CommentStatus status);

    List<CommentEntity> findByParentIdAndStatusOrderByCreatedAtAsc(UUID parentId, CommentStatus status);

    /**
     * Loads a root comment with {@code SELECT ... FOR SHARE} before a reply is attached to it: the removal of the root
     * updates that row, so it either waits for the reply (and then removes it too) or is seen by this read.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from CommentEntity c where c.id = :id")
    Optional<CommentEntity> findByIdForReply(@Param("id") UUID id);
}
