package com.project.online_platform.interaction.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.project.online_platform.interaction.entity.CommentEntity;

/** A visible comment; replies are nested one level under their root comment. */
public record CommentResponse(
        UUID id,
        UUID lessonId,
        UUID parentId,
        UUID authorId,
        String content,
        boolean edited,
        Instant createdAt,
        Instant updatedAt,
        List<CommentResponse> replies) {

    public static CommentResponse from(CommentEntity comment, List<CommentResponse> replies) {
        return new CommentResponse(comment.getId(), comment.getLessonId(), comment.getParentId(),
                comment.getAuthorId(), comment.getContent(), comment.isEdited(), comment.getCreatedAt(),
                comment.getUpdatedAt(), replies);
    }
}
