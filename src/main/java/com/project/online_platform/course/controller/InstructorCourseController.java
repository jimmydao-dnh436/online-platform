package com.project.online_platform.course.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.project.online_platform.course.dto.request.ChangeCourseVisibilityRequest;
import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.InstructorCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-CRS-03, UC-CRS-06, UC-CRS-07 - instructor course lifecycle. */
@RestController
@RequestMapping({ "/api/v1/instructor/courses"})
public class InstructorCourseController {

    private final CourseService courseService;
    private final CurrentUserProvider currentUser;

    public InstructorCourseController(CourseService courseService, CurrentUserProvider currentUser) {
        this.courseService = courseService;
        this.currentUser = currentUser;
    }

    /**
     * FR-CRS-12: the caller's courses. The platform permission {@code course:create} (held by every account) is the
     * entry ticket of the instructor area; method security answers 403 ACCESS_DENIED without it.
     */
    @PreAuthorize("hasAuthority('course:create')")
    @GetMapping
    public PageResponse<InstructorCourseItem> list(@RequestParam(required = false) String q,
            @RequestParam(required = false) CourseStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletRequest request) {
        return courseService.listCourses(currentUser.requireUserId(request), q, status, page, size);
    }

    /** FR-CRS-05: create a Draft course. Needs the platform permission {@code course:create}. */
    @PreAuthorize("hasAuthority('course:create')")
    @PostMapping
    public ResponseEntity<CourseResponse> create(@Valid @RequestBody CreateCourseRequest body,
            HttpServletRequest request) {
        CourseResponse created = courseService.createCourse(currentUser.requireUserId(request), body);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    /** Read a course in the instructor editor. */
    @GetMapping("/{courseId}")
    public CourseResponse get(@PathVariable UUID courseId, HttpServletRequest request) {
        return courseService.getCourse(currentUser.requireUserId(request), courseId);
    }

    /** FR-CRS-06: edit course information. */
    @PatchMapping("/{courseId}")
    public CourseResponse update(@PathVariable UUID courseId,
            @Valid @RequestBody UpdateCourseRequest body, HttpServletRequest request) {
        return courseService.updateCourse(currentUser.requireUserId(request), courseId, body);
    }

    /** FR-CRS-11: publish, hide or restore the course. */
    @PatchMapping("/{courseId}/visibility")
    public CourseResponse changeVisibility(@PathVariable UUID courseId,
            @Valid @RequestBody ChangeCourseVisibilityRequest body, HttpServletRequest request) {
        return courseService.changeVisibility(currentUser.requireUserId(request), courseId, body.visibility(),
                body.expectedVersion());
    }
}
