package com.project.online_platform.interaction.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.request.UpdateNotificationPreferencesRequest;
import com.project.online_platform.interaction.dto.response.NotificationPreferencesResponse;
import com.project.online_platform.interaction.service.NotificationPreferenceService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

/** FR-INT-10: the signed-in user's own notification preferences; any account may use it, for itself only. */
@RestController
@RequestMapping("/api/v1/notification-preferences")
@RequiredArgsConstructor
public class NotificationPreferenceController {

    private final NotificationPreferenceService service;
    private final CurrentUserProvider currentUser;

    @GetMapping
    public NotificationPreferencesResponse get(HttpServletRequest request) {
        return service.get(currentUser.requireUserId(request));
    }

    @PatchMapping
    public NotificationPreferencesResponse update(@RequestBody UpdateNotificationPreferencesRequest body,
            HttpServletRequest request) {
        return service.update(currentUser.requireUserId(request), body);
    }
}
