package com.project.online_platform.course.controller;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.service.CourseService;
import com.project.online_platform.course.security.*;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/instructor/courses")
public class InstructorCourseController {

    private final CourseService courseService;
    private final CurrentUserProvider currentUser;

    public InstructorCourseController(CourseService courseService, CurrentUserProvider currentUser) {
        this.courseService = courseService;
        this.currentUser = currentUser;
    }

    @PostMapping
    // Khi  có module account xong và có Spring Security sẽ thực hiện phân quyền và quản lý 

    // @PreAuthorize("hasRole('INSTRUCTOR')")   

    public ResponseEntity<CourseResponse> create(@Valid @RequestBody CreateCourseRequest request) {
        CourseResponse created = courseService.createCourse(currentUser.currentUserId(), request);

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }
}