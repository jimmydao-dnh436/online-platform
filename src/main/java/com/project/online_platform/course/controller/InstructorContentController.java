package com.project.online_platform.course.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.project.online_platform.course.dto.request.CreateLessonRequest;
import com.project.online_platform.course.dto.request.CreateSectionRequest;
import com.project.online_platform.course.dto.request.ReorderRequest;
import com.project.online_platform.course.dto.request.UpdateLessonRequest;
import com.project.online_platform.course.dto.request.UpdateSectionRequest;
import com.project.online_platform.course.dto.response.SectionResponse;
import com.project.online_platform.course.service.CourseContentService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-CRS-04 Organise chapters and lessons, UC-CRS-05 Manage lesson materials. */
@RestController
@RequestMapping("/api/v1/instructor/courses/{courseId}")
public class InstructorContentController {

    private final CourseContentService contentService;
    private final CurrentUserProvider currentUser;

    public InstructorContentController(CourseContentService contentService, CurrentUserProvider currentUser) {
        this.contentService = contentService;
        this.currentUser = currentUser;
    }

    @GetMapping("/sections")
    public List<SectionResponse> list(@PathVariable UUID courseId, HttpServletRequest request) {
        return contentService.listSections(currentUser.requireUserId(request), courseId);
    }

    @PostMapping("/sections")
    public ResponseEntity<SectionResponse> createSection(@PathVariable UUID courseId,
            @Valid @RequestBody CreateSectionRequest body, HttpServletRequest request) {
        SectionResponse created = contentService.createSection(currentUser.requireUserId(request), courseId, body);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{sectionId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/sections/{sectionId}")
    public SectionResponse updateSection(@PathVariable UUID courseId, @PathVariable UUID sectionId,
            @Valid @RequestBody UpdateSectionRequest body, HttpServletRequest request) {
        return contentService.updateSection(currentUser.requireUserId(request), courseId, sectionId, body);
    }

    @DeleteMapping("/sections/{sectionId}")
    public ResponseEntity<Void> deleteSection(@PathVariable UUID courseId, @PathVariable UUID sectionId,
            HttpServletRequest request) {
        contentService.deleteSection(currentUser.requireUserId(request), courseId, sectionId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/sections/order")
    public List<SectionResponse> reorderSections(@PathVariable UUID courseId,
            @Valid @RequestBody ReorderRequest body, HttpServletRequest request) {
        return contentService.reorderSections(currentUser.requireUserId(request), courseId, body);
    }

    @PostMapping("/sections/{sectionId}/lessons")
    public ResponseEntity<SectionResponse.LessonResponse> createLesson(@PathVariable UUID courseId,
            @PathVariable UUID sectionId, @Valid @RequestBody CreateLessonRequest body,
            HttpServletRequest request) {
        SectionResponse.LessonResponse created = contentService.createLesson(
                currentUser.requireUserId(request), courseId, sectionId, body);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{lessonId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/sections/{sectionId}/lessons/{lessonId}")
    public SectionResponse.LessonResponse updateLesson(@PathVariable UUID courseId, @PathVariable UUID sectionId,
            @PathVariable UUID lessonId, @Valid @RequestBody UpdateLessonRequest body,
            HttpServletRequest request) {
        return contentService.updateLesson(currentUser.requireUserId(request), courseId, sectionId, lessonId,
                body);
    }

    @DeleteMapping("/sections/{sectionId}/lessons/{lessonId}")
    public ResponseEntity<Void> deleteLesson(@PathVariable UUID courseId, @PathVariable UUID sectionId,
            @PathVariable UUID lessonId, HttpServletRequest request) {
        contentService.deleteLesson(currentUser.requireUserId(request), courseId, sectionId, lessonId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/sections/{sectionId}/lessons/order")
    public List<SectionResponse.LessonResponse> reorderLessons(@PathVariable UUID courseId,
            @PathVariable UUID sectionId, @Valid @RequestBody ReorderRequest body, HttpServletRequest request) {
        return contentService.reorderLessons(currentUser.requireUserId(request), courseId, sectionId, body);
    }
}
