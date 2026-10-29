package com.project.online_platform.interaction.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.response.NotificationResponse;
import com.project.online_platform.interaction.dto.response.UnreadCountResponse;
import com.project.online_platform.interaction.service.NotificationService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;

/** UC-INT-04 - in-app notifications of the current user (FR-INT-07, FR-INT-08). */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserProvider currentUser;

    public NotificationController(NotificationService notificationService, CurrentUserProvider currentUser) {
        this.notificationService = notificationService;
        this.currentUser = currentUser;
    }

    /** 1. My notifications, newest first; {@code unreadOnly=true} hides the read ones. */
    @GetMapping
    public PagedModel<NotificationResponse> list(@RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        return new PagedModel<>(notificationService.list(currentUser.requireUserId(request),
                Boolean.TRUE.equals(unreadOnly), Pages.of(page, size)));
    }

    /** 2. Badge counter for FR-INT-08. */
    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount(HttpServletRequest request) {
        return new UnreadCountResponse(notificationService.unreadCount(currentUser.requireUserId(request)));
    }

    /** 3. Mark one of my notifications as read (idempotent). */
    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(@PathVariable UUID notificationId, HttpServletRequest request) {
        return notificationService.markRead(currentUser.requireUserId(request), notificationId);
    }

    /** 4. Mark every unread notification of mine as read; answers how many changed. */
    @PostMapping("/read-all")
    public UnreadCountResponse markAllRead(HttpServletRequest request) {
        int updated = notificationService.markAllRead(currentUser.requireUserId(request));
        return new UnreadCountResponse(updated);
    }
}
