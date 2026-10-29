package com.project.online_platform.interaction.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.interaction.dto.response.AnnouncementResponse;
import com.project.online_platform.interaction.service.AnnouncementService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;

/** FR-INT-11: enrolled learners and the course team read the announcements of a course. */
@RestController
@RequestMapping("/api/v1/courses/{courseId}/announcements")
public class CourseAnnouncementController {

    private final AnnouncementService announcementService;
    private final CurrentUserProvider currentUser;

    public CourseAnnouncementController(AnnouncementService announcementService,
            CurrentUserProvider currentUser) {
        this.announcementService = announcementService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public PagedModel<AnnouncementResponse> list(@PathVariable UUID courseId,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        return new PagedModel<>(announcementService.list(currentUser.requireUserId(request),
                currentUser.isAdmin(request), courseId, Pages.of(page, size)));
    }
}
