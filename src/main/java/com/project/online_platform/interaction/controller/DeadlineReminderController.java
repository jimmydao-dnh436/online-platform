package com.project.online_platform.interaction.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.request.CreateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.request.UpdateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.response.DeadlineReminderResponse;
import com.project.online_platform.interaction.service.DeadlineReminderService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** FR-INT-09: the course owner sets, lists, edits and deletes the deadlines learners are reminded about. */
@RestController
@RequestMapping("/api/v1/instructor/courses/{courseId}/deadline-reminders")
public class DeadlineReminderController {

    private final DeadlineReminderService deadlineReminderService;
    private final CurrentUserProvider currentUser;

    public DeadlineReminderController(DeadlineReminderService deadlineReminderService,
            CurrentUserProvider currentUser) {
        this.deadlineReminderService = deadlineReminderService;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<DeadlineReminderResponse> create(@PathVariable UUID courseId,
            @Valid @RequestBody CreateDeadlineReminderRequest body, HttpServletRequest request) {
        DeadlineReminderResponse created = deadlineReminderService.create(currentUser.requireUserId(request),
                courseId, body);
        return ResponseEntity.created(URI.create("/api/v1/instructor/courses/" + courseId
                + "/deadline-reminders/" + created.id())).body(created);
    }

    @GetMapping
    public PagedModel<DeadlineReminderResponse> list(@PathVariable UUID courseId,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        return new PagedModel<>(deadlineReminderService.list(currentUser.requireUserId(request), courseId,
                Pages.of(page, size)));
    }

    @PatchMapping("/{reminderId}")
    public DeadlineReminderResponse update(@PathVariable UUID courseId, @PathVariable UUID reminderId,
            @Valid @RequestBody UpdateDeadlineReminderRequest body, HttpServletRequest request) {
        return deadlineReminderService.update(currentUser.requireUserId(request), courseId, reminderId, body);
    }

    @DeleteMapping("/{reminderId}")
    public ResponseEntity<Void> delete(@PathVariable UUID courseId, @PathVariable UUID reminderId,
            HttpServletRequest request) {
        deadlineReminderService.delete(currentUser.requireUserId(request), courseId, reminderId);
        return ResponseEntity.noContent().build();
    }
}
