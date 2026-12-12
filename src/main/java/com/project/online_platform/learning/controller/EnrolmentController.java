package com.project.online_platform.learning.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.dto.response.EnrolmentResponse;
import com.project.online_platform.learning.dto.response.MyCourseItem;
import com.project.online_platform.learning.service.EnrolmentService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;

/** UC-LRN-01 and UC-LRN-02 - endpoints 1 to 4 of docs/api/learning-api.md. */
@RestController
@RequestMapping("/api/v1/learning")
public class EnrolmentController {

    private final EnrolmentService enrolmentService;
    private final CurrentUserProvider currentUser;

    public EnrolmentController(EnrolmentService enrolmentService, CurrentUserProvider currentUser) {
        this.enrolmentService = enrolmentService;
        this.currentUser = currentUser;
    }

    /** 1. Enrol (FR-LRN-01): 201 for a new enrolment, 200 when a learner who left comes back. */
    // Method security (a 403 ACCESS_DENIED Problem Details answers a refusal) so the matrix, not this class, decides
    // who may enrol. Today every authenticated account holds enrolment:self.
    @PreAuthorize("hasAuthority('enrolment:self')")
    @PostMapping("/courses/{courseId}/enrolment")
    public ResponseEntity<EnrolmentResponse> enrol(@PathVariable UUID courseId, HttpServletRequest request) {
        var result = enrolmentService.enrol(currentUser.requireUserId(request), currentUser.isAdmin(request), courseId);
        if (result.created()) {
            return ResponseEntity.created(URI.create("/api/v1/learning/courses/" + courseId + "/enrolment"))
                    .body(result.enrolment());
        }
        return ResponseEntity.ok(result.enrolment());
    }

    /** 2. Leave (FR-LRN-02). */
    // Same permission as enrolling: leaving is the other half of managing one's own enrolment.
    @PreAuthorize("hasAuthority('enrolment:self')")
    @DeleteMapping("/courses/{courseId}/enrolment")
    public ResponseEntity<Void> leave(@PathVariable UUID courseId, HttpServletRequest request) {
        enrolmentService.leave(currentUser.requireUserId(request), courseId);
        return ResponseEntity.noContent().build();
    }

    /** 3. My enrolment in a course (404 = not enrolled). */
    @GetMapping("/courses/{courseId}/enrolment")
    public EnrolmentResponse get(@PathVariable UUID courseId, HttpServletRequest request) {
        return enrolmentService.get(currentUser.requireUserId(request), courseId);
    }

    /** 4. My Courses (FR-LRN-03). */
    @GetMapping("/my-courses")
    public PagedModel<MyCourseItem> myCourses(@RequestParam(required = false) EnrolmentStatus status,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        return new PagedModel<>(enrolmentService.myCourses(currentUser.requireUserId(request), status,
                Pages.of(page, size)));
    }
}
