package com.project.online_platform.demo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.shared.contract.ContentModeration;
import com.project.online_platform.shared.contract.ContentReportView;
import com.project.online_platform.shared.error.ApiException;

/** In-memory stand-in for the Interaction module's ContentModeration. Demo profile only. */
@Component
@Primary
@Profile("demo")
class DemoContentModeration implements ContentModeration {

    private final Map<UUID, ContentReportView> reports = new LinkedHashMap<>();

    DemoContentModeration() {
        add(1, "Buy cheap followers at example.invalid", "Spam", "2026-10-30T09:00:00Z");
        add(2, "This lesson is useless, the teacher is stupid", "Abusive language", "2026-10-31T14:30:00Z");
    }

    private void add(long n, String excerpt, String reason, String createdAt) {
        UUID id = new UUID(5, n);
        reports.put(id, new ContentReportView(id, new UUID(7, n), excerpt, DemoData.LEARNER_BINH, DemoData.COURSE_DB,
                new UUID(1, 1), DemoData.LEARNER_AN, reason, "OPEN", Instant.parse(createdAt), null));
    }

    @Override
    public synchronized Page<ContentReportView> findReports(String status, Pageable pageable) {
        List<ContentReportView> found = new ArrayList<>();
        for (ContentReportView r : reports.values()) {
            if (status == null || status.equals(r.status())) {
                found.add(r);
            }
        }
        found.sort(Comparator.comparing(ContentReportView::createdAt));
        return DemoPages.of(found, pageable);
    }

    @Override
    public synchronized Optional<ContentReportView> findReport(UUID reportId) {
        return Optional.ofNullable(reports.get(reportId));
    }

    @Override
    public synchronized ContentReportView resolve(UUID reportId, boolean removeContent, UUID adminId, String note) {
        ContentReportView old = reports.get(reportId);
        if (old == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "Report not found");
        }
        ContentReportView updated = new ContentReportView(old.id(), old.commentId(), old.commentExcerpt(),
                old.commentAuthorId(), old.courseId(), old.lessonId(), old.reporterId(), old.reason(),
                removeContent ? "RESOLVED" : "DISMISSED", old.createdAt(), Instant.now());
        reports.put(reportId, updated);
        return updated;
    }
}
