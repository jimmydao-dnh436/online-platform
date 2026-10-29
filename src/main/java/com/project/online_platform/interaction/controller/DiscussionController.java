package com.project.online_platform.interaction.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.request.CreateCommentRequest;
import com.project.online_platform.interaction.dto.response.CommentResponse;
import com.project.online_platform.interaction.service.DiscussionService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-INT-01 - view a lesson discussion and post comments or replies (FR-INT-01..03). */
@RestController
@RequestMapping("/api/v1/lessons/{lessonId}/discussion")
public class DiscussionController {

    private final DiscussionService discussionService;
    private final CurrentUserProvider currentUser;

    public DiscussionController(DiscussionService discussionService, CurrentUserProvider currentUser) {
        this.discussionService = discussionService;
        this.currentUser = currentUser;
    }

    /** FR-INT-03: visible root comments of a lesson, oldest first, each with its replies. */
    @GetMapping
    public PagedModel<CommentResponse> list(@PathVariable UUID lessonId,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        return new PagedModel<>(discussionService.list(currentUser.requireUserId(request),
                currentUser.isAdmin(request), lessonId, Pages.of(page, size)));
    }

    /** FR-INT-01 / FR-INT-02: post a comment, or a reply when {@code parentCommentId} is set. */
    @PostMapping
    public ResponseEntity<CommentResponse> post(@PathVariable UUID lessonId,
            @Valid @RequestBody CreateCommentRequest body, HttpServletRequest request) {
        CommentResponse created = discussionService.post(currentUser.requireUserId(request),
                currentUser.isAdmin(request), lessonId, body);
        return ResponseEntity.created(URI.create("/api/v1/comments/" + created.id())).body(created);
    }
}
