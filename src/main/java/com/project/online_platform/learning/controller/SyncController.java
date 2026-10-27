package com.project.online_platform.learning.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.learning.dto.request.SyncRequest;
import com.project.online_platform.learning.dto.response.SyncResponse;
import com.project.online_platform.learning.service.OfflineSyncService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-OFF-06 - endpoint 11 of docs/api/learning-api.md. */
@RestController
@RequestMapping("/api/v1/learning/sync")
public class SyncController {

    private final OfflineSyncService sync;
    private final CurrentUserProvider currentUser;

    public SyncController(OfflineSyncService sync, CurrentUserProvider currentUser) {
        this.sync = sync;
        this.currentUser = currentUser;
    }

    /** 11. Send the offline queue (FR-OFF-09, FR-OFF-12). */
    @PostMapping
    public SyncResponse sync(@Valid @RequestBody SyncRequest body, HttpServletRequest request) {
        return sync.sync(currentUser.requireUserId(request), body.operations());
    }
}
