package com.project.online_platform.assessment.service;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.dto.MyAttemptResponse;
import com.project.online_platform.assessment.dto.PageResponse;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AttemptHistoryRow;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.shared.web.Pages;

/**
 * The learner's own attempts across courses. Ownership is the filter itself (the caller's id), so no course permission
 * is involved; the list shows nothing the learner did not produce. One query for the rows, one for their courses.
 */
@Service
public class AttemptHistoryService {

    private final AssessmentAttemptRepository attempts;
    private final CourseApi courseApi;

    public AttemptHistoryService(AssessmentAttemptRepository attempts, CourseApi courseApi) {
        this.attempts = attempts;
        this.courseApi = courseApi;
    }

    /** @param courseId optional filter; null lists every course */
    @Transactional(readOnly = true)
    public PageResponse<MyAttemptResponse> listOwn(UUID studentId, UUID courseId, int page, int size) {
        Pageable pageable = Pages.of(page, size);
        Page<AttemptHistoryRow> rows = courseId == null
                ? attempts.findHistory(studentId, pageable)
                : attempts.findHistoryOfCourse(studentId, courseId, pageable);
        Map<UUID, CourseRef> courses = courseApi.findCourses(
                rows.stream().map(AttemptHistoryRow::courseId).collect(Collectors.toSet()));
        return PageResponse.from(rows.map(row -> toResponse(row, courses.get(row.courseId()))));
    }

    private static MyAttemptResponse toResponse(AttemptHistoryRow row, CourseRef course) {
        return new MyAttemptResponse(
                row.attemptId(),
                row.assessmentId(),
                row.assessmentTitle(),
                row.courseId(),
                course == null ? null : course.title(),
                row.mode(),
                row.status(),
                row.offlineSync(),
                row.status() == AttemptStatus.IN_PROGRESS ? null : row.score(),
                row.maxPoints(),
                row.startedAt(),
                row.submittedAt(),
                row.maxAttempts(),
                row.deadlineAt());
    }
}
