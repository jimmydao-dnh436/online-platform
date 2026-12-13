package com.project.online_platform.admin.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.admin.dto.AdminCourseResponse;
import com.project.online_platform.admin.dto.ChangeCourseVisibilityRequest;
import com.project.online_platform.admin.service.CourseModerationService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * UC-ADM-02 - endpoints 4 and 5 of docs/api/admin-api.md. Named differently from the Course module's
 * {@code AdminCourseController} so the two Spring beans do not clash.
 */
@RestController
@RequestMapping("/api/v1/admin/courses")
public class AdminCourseModerationController {

    private final CourseModerationService service;
    private final CurrentUserProvider currentUser;

    public AdminCourseModerationController(CourseModerationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 4. List and search all courses (FR-ADM-03). */
    @GetMapping
    public PagedModel<AdminCourseResponse> search(@RequestParam(required = false) String q,
            @RequestParam(required = false) String status, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return new PagedModel<>(service.search(q, status, Pages.of(page, size)).map(AdminCourseResponse::from));
    }

    /**
     * 5. Hide or restore (FR-ADM-04). Guarded by the permission {@code course:moderate} (granted to ADMIN by the
     * default RBAC matrix) instead of a role name. Spring Security answers 403 {@code ACCESS_DENIED} before this
     * method runs; the caller's id is still needed for the audit entry.
     */
    @PatchMapping("/{courseId}/visibility")
    @PreAuthorize("hasAuthority('course:moderate')")
    public AdminCourseResponse changeVisibility(@PathVariable UUID courseId,
            @Valid @RequestBody ChangeCourseVisibilityRequest body, HttpServletRequest request) {
        return AdminCourseResponse.from(service.changeVisibility(currentUser.requireUserId(request), courseId,
                body.visibility(), body.reason()));
    }
}
