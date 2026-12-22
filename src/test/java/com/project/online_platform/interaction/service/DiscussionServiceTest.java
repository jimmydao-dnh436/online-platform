package com.project.online_platform.interaction.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import com.project.online_platform.course.LessonRef;
import com.project.online_platform.interaction.dto.request.CreateCommentRequest;
import com.project.online_platform.interaction.dto.request.UpdateCommentRequest;
import com.project.online_platform.interaction.dto.response.CommentResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.CommentStatus;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.CommentRepository;
import com.project.online_platform.shared.error.ApiException;

/** UC-INT-01: comments, replies, view, edit and delete (FR-INT-01..05). */
class DiscussionServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-29T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final CommentRepository comments = mock(CommentRepository.class);
    private final DiscussionAccess access = mock(DiscussionAccess.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final CommentRemovalService removal = new CommentRemovalService(comments, CLOCK);
    private final DiscussionService service = new DiscussionService(comments, access, removal, notifications, CLOCK);

    private final UUID courseId = UUID.randomUUID();
    private final UUID lessonId = UUID.randomUUID();
    private final UUID learner = UUID.randomUUID();

    DiscussionServiceTest() {
        when(access.requireLesson(lessonId)).thenReturn(new LessonRef(lessonId, courseId, UUID.randomUUID(),
                "Chapter", 1, 1, "Lesson", "TEXT", null));
        when(comments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private CommentEntity existing(UUID authorId, UUID parentId, String content) {
        CommentEntity comment = CommentEntity.post(lessonId, courseId, authorId, parentId, content, NOW);
        when(comments.findById(comment.getId())).thenReturn(Optional.of(comment));
        when(comments.findByIdForReply(comment.getId())).thenReturn(Optional.of(comment));
        return comment;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void postsARootComment() {
        CommentResponse response = service.post(learner, false, lessonId, new CreateCommentRequest("  hello  ", null));

        assertNotNull(response.id());
        assertEquals("hello", response.content());
        assertEquals(learner, response.authorId());
        assertTrue(response.replies().isEmpty());
        verifyNoInteractions(notifications);
    }

    @Test
    void repliesToARootCommentAndNotifiesItsAuthor() {
        UUID author = UUID.randomUUID();
        CommentEntity parent = existing(author, null, "root");

        CommentResponse response = service.post(learner, false, lessonId,
                new CreateCommentRequest("reply", parent.getId()));

        assertEquals(parent.getId(), response.parentId());
        verify(notifications).notifyCommentReply(any(CommentEntity.class), eq(parent));
    }

    @Test
    void rejectsAReplyToAReply() {
        CommentEntity parent = existing(UUID.randomUUID(), null, "root");
        CommentEntity reply = existing(UUID.randomUUID(), parent.getId(), "reply");

        assertCode("VALIDATION_ERROR",
                () -> service.post(learner, false, lessonId, new CreateCommentRequest("nested", reply.getId())));
    }

    @Test
    void authorEditsOwnComment() {
        CommentEntity comment = existing(learner, null, "old");

        CommentResponse response = service.edit(learner, false, comment.getId(), new UpdateCommentRequest("new"));

        assertEquals("new", response.content());
        assertTrue(response.edited());
        assertCode("COMMENT_FORBIDDEN",
                () -> service.edit(UUID.randomUUID(), false, comment.getId(), new UpdateCommentRequest("hack")));
        verify(access).requireWritableParticipant(learner, false, courseId);
    }

    @Test
    void authorWhoLeftTheCourseCannotEditAnymore() {
        CommentEntity comment = existing(learner, null, "old");
        doThrow(InteractionErrors.discussionForbidden()).when(access)
                .requireWritableParticipant(learner, false, courseId);

        assertCode("DISCUSSION_FORBIDDEN",
                () -> service.edit(learner, false, comment.getId(), new UpdateCommentRequest("new")));

        assertEquals("old", comment.getContent());
        assertFalse(comment.isEdited());
    }

    @Test
    void commentsOfAHiddenCourseCannotBeEdited() {
        CommentEntity comment = existing(learner, null, "old");
        doThrow(InteractionErrors.courseHidden()).when(access).requireWritableParticipant(learner, false, courseId);

        assertCode("COURSE_HIDDEN",
                () -> service.edit(learner, false, comment.getId(), new UpdateCommentRequest("new")));

        assertEquals("old", comment.getContent());
    }

    @Test
    void authorCanStillDeleteOwnCommentAfterLeavingOrWhenTheCourseIsHidden() {
        CommentEntity comment = existing(learner, null, "mine");
        // Deleting must not depend on the write-access check that edit uses.
        doThrow(InteractionErrors.courseHidden()).when(access).requireWritableParticipant(any(), eq(false), any());
        doThrow(InteractionErrors.discussionForbidden()).when(access).requireParticipant(any(), eq(false), any());

        service.delete(learner, false, comment.getId());

        assertFalse(comment.isVisible());
    }

    @Test
    void authorDeletesOwnCommentWithoutNotice() {
        CommentEntity comment = existing(learner, null, "mine");

        service.delete(learner, false, comment.getId());

        assertFalse(comment.isVisible());
        verifyNoInteractions(notifications);
    }

    @Test
    void moderatorDeletionAlsoRemovesRepliesAndNotifiesTheAuthor() {
        CommentEntity root = existing(UUID.randomUUID(), null, "root");
        CommentEntity reply = existing(UUID.randomUUID(), root.getId(), "reply");
        when(comments.findByParentIdAndStatusOrderByCreatedAtAsc(root.getId(), CommentStatus.VISIBLE))
                .thenReturn(List.of(reply));
        UUID moderator = UUID.randomUUID();
        when(access.isModerator(moderator, false, courseId)).thenReturn(true);

        service.delete(moderator, false, root.getId());

        assertFalse(root.isVisible());
        assertFalse(reply.isVisible());
        verify(notifications).notifyCommentRemoved(eq(root), eq(moderator), any());
    }

    @Test
    void listsRootCommentsWithTheirReplies() {
        CommentEntity root = existing(UUID.randomUUID(), null, "root");
        CommentEntity reply = existing(UUID.randomUUID(), root.getId(), "reply");
        PageRequest pageable = PageRequest.of(0, 20);
        when(comments.findByLessonIdAndParentIdIsNullAndStatusOrderByCreatedAtAsc(lessonId, CommentStatus.VISIBLE,
                pageable)).thenReturn(new PageImpl<>(List.of(root)));
        when(comments.findByParentIdInAndStatusOrderByCreatedAtAsc(List.of(root.getId()), CommentStatus.VISIBLE))
                .thenReturn(List.of(reply));

        Page<CommentResponse> page = service.list(learner, false, lessonId, pageable);

        assertEquals(1, page.getTotalElements());
        assertEquals(1, page.getContent().get(0).replies().size());
        assertEquals(reply.getId(), page.getContent().get(0).replies().get(0).id());
    }

    @Test
    void hiddenCommentsCannotBeEditedOrDeleted() {
        CommentEntity comment = existing(learner, null, "gone");
        comment.remove(learner, NOW);

        assertCode("COMMENT_NOT_FOUND", () -> service.edit(learner, false, comment.getId(), new UpdateCommentRequest("x")));
        assertCode("COMMENT_NOT_FOUND", () -> service.delete(learner, false, comment.getId()));
    }

    @Test
    void discussionAccessErrorsAreReturned() {
        doThrow(InteractionErrors.discussionForbidden()).when(access)
                .requireWritableParticipant(learner, false, courseId);

        assertCode("DISCUSSION_FORBIDDEN",
                () -> service.post(learner, false, lessonId, new CreateCommentRequest("hi", null)));
    }

    @Test
    void nothingCanBePostedInAHiddenCourseSoPostingFollowsTheSameRuleAsEditing() {
        doThrow(InteractionErrors.courseHidden()).when(access).requireWritableParticipant(learner, false, courseId);

        assertCode("COURSE_HIDDEN",
                () -> service.post(learner, false, lessonId, new CreateCommentRequest("hi", null)));

        verify(comments, never()).save(any());
        verifyNoInteractions(notifications);
    }
}
