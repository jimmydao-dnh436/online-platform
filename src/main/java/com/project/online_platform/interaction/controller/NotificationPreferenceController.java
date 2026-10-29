package com.project.online_platform.interaction.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.request.UpdateNotificationPreferencesRequest;
import com.project.online_platform.interaction.dto.response.NotificationPreferenceResponse;
import com.project.online_platform.interaction.service.NotificationService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** FR-INT-10: the current user chooses which notifications to receive. */
@RestController
@RequestMapping("/api/v1/notification-preferences")
public class NotificationPreferenceController {

    private final NotificationService notificationService;
    private final CurrentUserProvider currentUser;

    public NotificationPreferenceController(NotificationService notificationService,
            CurrentUserProvider currentUser) {
        this.notificationService = notificationService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public NotificationPreferenceResponse get(HttpServletRequest request) {
        return notificationService.getPreferences(currentUser.requireUserId(request));
    }

    /** Null fields keep their current value. */
    @PatchMapping
    public NotificationPreferenceResponse update(@Valid @RequestBody UpdateNotificationPreferencesRequest body,
            HttpServletRequest request) {
        return notificationService.updatePreferences(currentUser.requireUserId(request), body);
    }
}
