package com.project.online_platform.course.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.request.AddCourseTeamMemberRequest;
import com.project.online_platform.course.dto.request.UpdateCourseTeamMemberRequest;
import com.project.online_platform.course.dto.response.CourseTeamMemberResponse;
import com.project.online_platform.course.dto.response.CourseTeamResponse;
import com.project.online_platform.course.service.CourseTeamService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** FR-CRS-14 (proposed UC-CRS-08): owner-only management of teaching assistants. */
@RestController
@RequestMapping("/api/v1/instructor/courses/{courseId}/team")
public class CourseTeamController {

    private final CourseTeamService teamService;
    private final CurrentUserProvider currentUser;

    public CourseTeamController(CourseTeamService teamService, CurrentUserProvider currentUser) {
        this.teamService = teamService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public CourseTeamResponse list(@PathVariable UUID courseId, HttpServletRequest request) {
        return teamService.list(currentUser.requireUserId(request), courseId);
    }

    @PostMapping
    public ResponseEntity<CourseTeamMemberResponse> add(@PathVariable UUID courseId,
            @Valid @RequestBody AddCourseTeamMemberRequest body, HttpServletRequest request) {
        CourseTeamMemberResponse created = teamService.add(currentUser.requireUserId(request), courseId, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/{userId}")
    public CourseTeamMemberResponse updateGrading(@PathVariable UUID courseId, @PathVariable UUID userId,
            @Valid @RequestBody UpdateCourseTeamMemberRequest body, HttpServletRequest request) {
        return teamService.updateGrading(currentUser.requireUserId(request), courseId, userId, body);
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> remove(@PathVariable UUID courseId, @PathVariable UUID userId,
            HttpServletRequest request) {
        teamService.remove(currentUser.requireUserId(request), courseId, userId);
        return ResponseEntity.noContent().build();
    }
}
