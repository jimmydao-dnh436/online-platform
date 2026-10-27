package com.project.online_platform.admin.controller;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.admin.dto.CourseStatisticsResponse;
import com.project.online_platform.admin.dto.DashboardResponse;
import com.project.online_platform.admin.dto.Granularity;
import com.project.online_platform.admin.dto.LearnerReportResponse;
import com.project.online_platform.admin.service.AdminStatisticsService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;

/** UC-ADM-04 (Could) - endpoints 9 to 12 of docs/api/admin-api.md. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminStatisticsController {

    private final AdminStatisticsService service;
    private final CurrentUserProvider currentUser;

    public AdminStatisticsController(AdminStatisticsService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 9. Dashboard (FR-ADM-07). Dates yyyy-MM-dd (UTC). */
    @GetMapping("/dashboard")
    public DashboardResponse dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Granularity granularity, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.dashboard(from, to, granularity);
    }

    /** 10. Figures of one course. */
    @GetMapping("/courses/{courseId}/statistics")
    public CourseStatisticsResponse courseStatistics(@PathVariable UUID courseId, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.courseStatistics(courseId);
    }

    /** 11. Individual learner report (FR-ADM-08). */
    @GetMapping("/users/{userId}/learning-report")
    public LearnerReportResponse learnerReport(@PathVariable UUID userId, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.learnerReport(userId);
    }

    /** 12. Learners of a course as CSV (FR-ADM-11). */
    @GetMapping("/courses/{courseId}/learners.csv")
    public ResponseEntity<byte[]> exportLearners(@PathVariable UUID courseId, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"course-" + courseId + "-learners.csv\"")
                .body(service.courseLearnersCsv(courseId));
    }
}
