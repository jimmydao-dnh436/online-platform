package com.project.online_platform.interaction.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.CommentStatus;

public interface CommentRepository extends JpaRepository<CommentEntity, UUID> {

    Page<CommentEntity> findByLessonIdAndParentIdIsNullAndStatusOrderByCreatedAtAsc(UUID lessonId,
            CommentStatus status, Pageable pageable);

    List<CommentEntity> findByParentIdInAndStatusOrderByCreatedAtAsc(Collection<UUID> parentIds,
            CommentStatus status);

    List<CommentEntity> findByParentIdAndStatusOrderByCreatedAtAsc(UUID parentId, CommentStatus status);
}
