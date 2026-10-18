package com.project.online_platform.learning.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.dto.response.LearnerProgressItem;
import com.project.online_platform.learning.service.CourseLearnersService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;

/** UC-LRN-06 (Could) - endpoint 12 of docs/api/learning-api.md. */
@RestController
@RequestMapping("/api/v1/learning/courses/{courseId}/learners")
public class CourseLearnersController {

    private final CourseLearnersService service;
    private final CurrentUserProvider currentUser;

    public CourseLearnersController(CourseLearnersService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 12. Learners of a course with their progress, for the course team (FR-LRN-12). */
    @GetMapping
    public PagedModel<LearnerProgressItem> learners(@PathVariable UUID courseId,
            @RequestParam(required = false) EnrolmentStatus status,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        return new PagedModel<>(service.learners(currentUser.requireUserId(request), courseId, status,
                Pages.of(page, size)));
    }
}
