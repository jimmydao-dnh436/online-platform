package com.project.online_platform.learning.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.learning.dto.request.CompleteLessonRequest;
import com.project.online_platform.learning.dto.request.SavePositionRequest;
import com.project.online_platform.learning.dto.response.CompleteLessonResponse;
import com.project.online_platform.learning.dto.response.CourseOutlineResponse;
import com.project.online_platform.learning.dto.response.LessonProgressResponse;
import com.project.online_platform.learning.dto.response.LessonViewResponse;
import com.project.online_platform.learning.dto.response.ProgressResponse;
import com.project.online_platform.learning.dto.response.ResumeResponse;
import com.project.online_platform.learning.service.StudyService;
import com.project.online_platform.learning.service.StudyService.PositionMode;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-LRN-03 to UC-LRN-05 - endpoints 5 to 10 of docs/api/learning-api.md. */
@RestController
@RequestMapping("/api/v1/learning/courses/{courseId}")
public class StudyController {

    private final StudyService study;
    private final CurrentUserProvider currentUser;

    public StudyController(StudyService study, CurrentUserProvider currentUser) {
        this.study = study;
        this.currentUser = currentUser;
    }

    /** 5. Outline with lesson states (FR-LRN-04). */
    @GetMapping("/outline")
    public CourseOutlineResponse outline(@PathVariable UUID courseId, HttpServletRequest request) {
        return study.outline(currentUser.requireUserId(request), courseId);
    }

    /** 6. Open a lesson (FR-LRN-05, FR-LRN-07, FR-LRN-11). */
    @GetMapping("/lessons/{lessonId}")
    public LessonViewResponse lesson(@PathVariable UUID courseId, @PathVariable UUID lessonId,
            HttpServletRequest request) {
        return study.openLesson(currentUser.requireUserId(request), courseId, lessonId);
    }

    /** 7. Save the position (FR-LRN-06). */
    @PutMapping("/lessons/{lessonId}/position")
    public LessonProgressResponse savePosition(@PathVariable UUID courseId, @PathVariable UUID lessonId,
            @Valid @RequestBody SavePositionRequest body, HttpServletRequest request) {
        return study.savePosition(currentUser.requireUserId(request), courseId, lessonId, body, PositionMode.LATEST);
    }

    /** 8. Mark the lesson completed (FR-LRN-08). Body optional. */
    @PostMapping("/lessons/{lessonId}/complete")
    public CompleteLessonResponse complete(@PathVariable UUID courseId, @PathVariable UUID lessonId,
            @RequestBody(required = false) CompleteLessonRequest body, HttpServletRequest request) {
        return study.complete(currentUser.requireUserId(request), courseId, lessonId,
                body == null ? null : body.recordedAt());
    }

    /** 9. Where to continue (FR-LRN-07). */
    @GetMapping("/resume")
    public ResumeResponse resume(@PathVariable UUID courseId, HttpServletRequest request) {
        return study.resume(currentUser.requireUserId(request), courseId);
    }

    /** 10. Course progress (FR-LRN-09, FR-LRN-10). */
    @GetMapping("/progress")
    public ProgressResponse progress(@PathVariable UUID courseId, HttpServletRequest request) {
        return study.progress(currentUser.requireUserId(request), courseId);
    }
}
