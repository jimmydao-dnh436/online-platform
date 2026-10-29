package com.project.online_platform.interaction.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.request.ReportCommentRequest;
import com.project.online_platform.interaction.dto.request.UpdateCommentRequest;
import com.project.online_platform.interaction.dto.response.CommentResponse;
import com.project.online_platform.interaction.dto.response.ReportResponse;
import com.project.online_platform.interaction.service.DiscussionService;
import com.project.online_platform.interaction.service.ReportService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-INT-01 and UC-INT-03 - edit, delete and report comments (FR-INT-04..06). */
@RestController
@RequestMapping("/api/v1/comments")
public class CommentController {

    private final DiscussionService discussionService;
    private final ReportService reportService;
    private final CurrentUserProvider currentUser;

    public CommentController(DiscussionService discussionService, ReportService reportService,
            CurrentUserProvider currentUser) {
        this.discussionService = discussionService;
        this.reportService = reportService;
        this.currentUser = currentUser;
    }

    /** FR-INT-04: the author edits their own comment. */
    @PatchMapping("/{commentId}")
    public CommentResponse edit(@PathVariable UUID commentId, @Valid @RequestBody UpdateCommentRequest body,
            HttpServletRequest request) {
        return discussionService.edit(currentUser.requireUserId(request), commentId, body);
    }

    /** FR-INT-04 (author) / FR-INT-05 (course team or administrator): soft-delete a comment. */
    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> delete(@PathVariable UUID commentId, HttpServletRequest request) {
        discussionService.delete(currentUser.requireUserId(request), currentUser.isAdmin(request), commentId);
        return ResponseEntity.noContent().build();
    }

    /** FR-INT-06: report an inappropriate comment to the administrators. */
    @PostMapping("/{commentId}/reports")
    public ResponseEntity<ReportResponse> report(@PathVariable UUID commentId,
            @Valid @RequestBody ReportCommentRequest body, HttpServletRequest request) {
        ReportResponse created = reportService.report(currentUser.requireUserId(request),
                currentUser.isAdmin(request), commentId, body);
        return ResponseEntity.created(URI.create("/api/v1/comments/" + commentId + "/reports/" + created.id()))
                .body(created);
    }
}
