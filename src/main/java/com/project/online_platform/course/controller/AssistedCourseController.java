package com.project.online_platform.course.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.response.AssistedCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.service.AssistedCourseService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;

/** "Courses you assist": any signed-in account lists its own teaching-assistant memberships. */
@RestController
@RequestMapping("/api/v1/instructor/assisted-courses")
public class AssistedCourseController {

    private final AssistedCourseService service;
    private final CurrentUserProvider currentUser;

    public AssistedCourseController(AssistedCourseService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping
    public PageResponse<AssistedCourseItem> list(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletRequest request) {
        return service.list(currentUser.requireUserId(request), page, size);
    }
}
