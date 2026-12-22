package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.CommentStatus;
import com.project.online_platform.interaction.repository.CommentRepository;

/** Soft-deletes a comment and, for a root comment, its replies (FR-INT-04, FR-INT-05). */
@Service
@Transactional
public class CommentRemovalService {

    private final CommentRepository comments;
    private final Clock clock;

    public CommentRemovalService(CommentRepository comments, Clock clock) {
        this.comments = comments;
        this.clock = clock;
    }

    public void remove(CommentEntity comment, UUID actorId) {
        Instant now = clock.instant();
        comment.remove(actorId, now);
        if (comment.getParentId() == null) {
            // Write the root first: it waits for a reply that is being posted, which the next query then finds.
            comments.flush();
            comments.findByParentIdAndStatusOrderByCreatedAtAsc(comment.getId(), CommentStatus.VISIBLE)
                    .forEach(reply -> reply.remove(actorId, now));
        }
    }
}
