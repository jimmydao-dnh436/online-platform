package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.LessonRef;
import com.project.online_platform.interaction.dto.request.CreateCommentRequest;
import com.project.online_platform.interaction.dto.request.UpdateCommentRequest;
import com.project.online_platform.interaction.dto.response.CommentResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.CommentStatus;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CommentRepository;

/** UC-INT-01: post comments, reply and view a lesson discussion (FR-INT-01..04). */
@Service
@Transactional
public class DiscussionService {

    private final CommentRepository comments;
    private final DiscussionAccess access;
    private final CommentRemovalService removal;
    private final NotificationService notifications;
    private final Clock clock;

    public DiscussionService(CommentRepository comments, DiscussionAccess access, CommentRemovalService removal,
            NotificationService notifications, Clock clock) {
        this.comments = comments;
        this.access = access;
        this.removal = removal;
        this.notifications = notifications;
        this.clock = clock;
    }

    /** FR-INT-03: root comments, oldest first, each with its replies. */
    @Transactional(readOnly = true)
    public Page<CommentResponse> list(UUID userId, boolean admin, UUID lessonId, Pageable pageable) {
        LessonRef lesson = access.requireLesson(lessonId);
        access.requireParticipant(userId, admin, lesson.courseId());

        Page<CommentEntity> roots = comments.findByLessonIdAndParentIdIsNullAndStatusOrderByCreatedAtAsc(
                lessonId, CommentStatus.VISIBLE, pageable);
        List<UUID> rootIds = roots.getContent().stream().map(CommentEntity::getId).toList();
        Map<UUID, List<CommentResponse>> replies = rootIds.isEmpty() ? Map.of()
                : comments.findByParentIdInAndStatusOrderByCreatedAtAsc(rootIds, CommentStatus.VISIBLE).stream()
                        .collect(Collectors.groupingBy(CommentEntity::getParentId, LinkedHashMap::new,
                                Collectors.mapping(comment -> CommentResponse.from(comment, List.of()),
                                        Collectors.toList())));

        return roots.map(root -> CommentResponse.from(root, replies.getOrDefault(root.getId(), List.of())));
    }

    /** FR-INT-01 / FR-INT-02: a root comment, or a reply to a root comment of the same lesson. */
    public CommentResponse post(UUID userId, boolean admin, UUID lessonId, CreateCommentRequest request) {
        LessonRef lesson = access.requireLesson(lessonId);
        // Same rule as edit: a hidden course takes no new comments, so moderation cannot be undone by fresh posts.
        access.requireWritableParticipant(userId, admin, lesson.courseId());

        UUID parentId = request.parentCommentId();
        CommentEntity parent = null;
        if (parentId != null) {
            parent = comments.findByIdForReply(parentId)
                    .filter(CommentEntity::isVisible)
                    .filter(candidate -> candidate.getLessonId().equals(lessonId) && candidate.getParentId() == null)
                    .orElseThrow(InteractionErrors::invalidReplyTarget);
        }

        CommentEntity posted = comments.save(CommentEntity.post(lessonId, lesson.courseId(), userId, parentId,
                request.content().trim(), clock.instant()));
        if (parent != null) {
            notifications.notifyCommentReply(posted, parent);
        }
        return CommentResponse.from(posted, List.of());
    }

    /**
     * FR-INT-04: only the author may edit a comment, and only while still a participant of a course that is not
     * hidden. Deleting your own comment has no such condition (see {@link #delete}).
     */
    public CommentResponse edit(UUID userId, boolean admin, UUID commentId, UpdateCommentRequest request) {
        CommentEntity comment = requireVisible(commentId);
        if (!comment.getAuthorId().equals(userId)) {
            throw InteractionErrors.commentForbidden("You can only edit your own comment");
        }
        access.requireWritableParticipant(userId, admin, comment.getCourseId());
        comment.edit(request.content().trim(), clock.instant());
        return CommentResponse.from(comment, List.of());
    }

    /** FR-INT-04 (author) and FR-INT-05 (course team or administrator). */
    public void delete(UUID userId, boolean admin, UUID commentId) {
        CommentEntity comment = requireVisible(commentId);
        boolean moderator = access.isModerator(userId, admin, comment.getCourseId());
        if (!comment.getAuthorId().equals(userId) && !moderator) {
            throw InteractionErrors.commentForbidden("You can only delete your own comment");
        }
        removal.remove(comment, userId);
        if (moderator && !comment.getAuthorId().equals(userId)) {
            notifications.notifyCommentRemoved(comment, userId, "A moderator removed this comment.");
        }
    }

    private CommentEntity requireVisible(UUID commentId) {
        return comments.findById(commentId)
                .filter(CommentEntity::isVisible)
                .orElseThrow(InteractionErrors::commentNotFound);
    }
}
