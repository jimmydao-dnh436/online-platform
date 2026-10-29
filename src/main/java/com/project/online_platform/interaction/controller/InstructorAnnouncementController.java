package com.project.online_platform.interaction.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.request.CreateAnnouncementRequest;
import com.project.online_platform.interaction.dto.response.AnnouncementResponse;
import com.project.online_platform.interaction.service.AnnouncementService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-INT-05 - the course team publishes an announcement (FR-INT-11). */
@RestController
@RequestMapping("/api/v1/instructor/courses/{courseId}/announcements")
public class InstructorAnnouncementController {

    private final AnnouncementService announcementService;
    private final CurrentUserProvider currentUser;

    public InstructorAnnouncementController(AnnouncementService announcementService,
            CurrentUserProvider currentUser) {
        this.announcementService = announcementService;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<AnnouncementResponse> publish(@PathVariable UUID courseId,
            @Valid @RequestBody CreateAnnouncementRequest body, HttpServletRequest request) {
        AnnouncementResponse created = announcementService.publish(currentUser.requireUserId(request), courseId,
                body);
        return ResponseEntity.created(URI.create("/api/v1/courses/" + courseId + "/announcements/"
                + created.id())).body(created);
    }
}
