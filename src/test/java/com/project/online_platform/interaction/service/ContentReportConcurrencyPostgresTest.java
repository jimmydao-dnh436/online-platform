package com.project.online_platform.interaction.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.admin.dto.ResolveReportRequest.Decision;
import com.project.online_platform.admin.service.ReportModerationService;
import com.project.online_platform.course.CoursePostgresTestBase;
import com.project.online_platform.interaction.dto.request.ReportCommentRequest;
import com.project.online_platform.shared.contract.ContentReportView;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;

/**
 * Real PostgreSQL: the two races on content reports that migration V15 closes.
 * <ul>
 *   <li>Two identical reports (same comment, same reporter) submitted at once: the partial unique index
 *       {@code uq_content_reports_open} lets one in and the other is answered {@code 409 ALREADY_REPORTED}.</li>
 *   <li>Two administrators deciding the same report at once: the {@code version} column lets one decision in and
 *       the other is answered {@code 409 REPORT_ALREADY_RESOLVED}, with no second removal, notification or audit.</li>
 * </ul>
 * The deterministic cases do not sleep: a transaction keeps its uncommitted write open until the competing request
 * is seen waiting for the lock in {@code pg_stat_activity}, then commits.
 */
class ContentReportConcurrencyPostgresTest extends CoursePostgresTestBase {

    @Autowired
    private ReportService reportService;
    @Autowired
    private ReportModerationService moderation;

    private final List<UUID> comments = new ArrayList<>();
    private final List<UUID> admins = new ArrayList<>();
    private UUID author;
    private UUID reporter;
    private UUID adminA;
    private UUID adminB;
    private UUID comment;

    /** One published course with a lesson and one visible comment by {@code author}, plus two administrators. */
    private void seed() {
        author = seedUser();
        reporter = seedUser();
        adminA = seedUser();
        adminB = seedUser();
        admins.addAll(List.of(adminA, adminB));
        UUID category = seedCategory(author, "PUBLIC");
        UUID course = seedCourse(author, category, "Reports " + UUID.randomUUID(), "reports-" + UUID.randomUUID(),
                "PUBLISHED");
        UUID section = UUID.randomUUID();
        UUID lesson = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter', 1)", section,
                course);
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, content_url, duration_seconds, "
                + "position) VALUES (?, ?, 'Lesson', 'VIDEO', 'https://example.test/v.mp4', 60, 1)", lesson, section);
        comment = UUID.randomUUID();
        comments.add(comment);
        jdbc.update("INSERT INTO comments (id, lesson_id, course_id, author_id, content, status, created_at, "
                + "updated_at) VALUES (?, ?, ?, ?, 'an insulting comment', 'VISIBLE', now(), now())",
                comment, lesson, course, author);
    }

    /** Runs before the base class removes users: reports go with their comments (ON DELETE CASCADE). */
    @AfterEach
    void removeReportRows() {
        for (UUID admin : admins) {
            jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                    + "(SELECT id FROM audit_entries WHERE actor_id = ?)", admin);
            jdbc.update("DELETE FROM audit_entries WHERE actor_id = ?", admin);
        }
        for (UUID c : comments) {
            jdbc.update("DELETE FROM comments WHERE id = ?", c);
        }
        comments.clear();
        admins.clear();
    }

    private static String codeOf(Throwable error) {
        assertThat(error).isInstanceOf(ApiException.class);
        return ((ApiException) error).getCode();
    }

    private int reports(String status) {
        return jdbc.queryForObject("SELECT count(*) FROM content_reports WHERE comment_id = ? AND status = ?",
                Integer.class, comment, status);
    }

    private UUID openReportRow() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO content_reports (id, comment_id, reporter_id, reason, status, created_at) "
                + "VALUES (?, ?, ?, 'abuse', 'OPEN', now())", id, comment, reporter);
        return id;
    }

    private int notifications(UUID user, String type) {
        return jdbc.queryForObject("SELECT count(*) FROM notifications WHERE user_id = ? AND type = ?",
                Integer.class, user, type);
    }

    private int audits(UUID report) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_entries WHERE target_id = ?", Integer.class, report);
    }

    // ------------------------------------------------------------------ two identical reports

    @Test
    void aDuplicateReportQueuedBehindAnUncommittedOneLosesOnTheUniqueIndex() throws Exception {
        seed();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> second = new AtomicReference<>();
        try {
            // The first report is inserted and flushed but not committed. The second one passes the friendly
            // "already reported" check (it cannot see an uncommitted row), then blocks on the same index entry.
            holdLockUntilCompetitorWaits(() -> {
                reportService.report(reporter, true, comment, new ReportCommentRequest("first"));
                second.set(pool.submit(() -> reportService.report(reporter, true, comment,
                        new ReportCommentRequest("second"))));
            }, "insert into content_reports");

            assertThatThrownBy(() -> second.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> {
                        assertThat(codeOf(e.getCause())).isEqualTo("ALREADY_REPORTED");
                        assertThat(((ApiException) e.getCause()).getStatus().value()).isEqualTo(409);
                    });
        } finally {
            pool.shutdownNow();
        }

        assertThat(reports("OPEN")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT reason FROM content_reports WHERE comment_id = ?", String.class,
                comment)).isEqualTo("first");
    }

    @Test
    void twoIdenticalReportsAtOnceLeaveOneOpenReportAndOneConflict() {
        seed();

        List<Callable<Object>> tasks = List.of(
                () -> reportService.report(reporter, true, comment, new ReportCommentRequest("one")),
                () -> reportService.report(reporter, true, comment, new ReportCommentRequest("two")));
        List<Outcome<Object>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        assertThat(outcomes.stream().filter(Outcome::succeeded).count()).isEqualTo(1);
        Outcome<Object> loser = outcomes.stream().filter(o -> !o.succeeded()).findFirst().orElseThrow();
        assertThat(codeOf(loser.error())).isEqualTo("ALREADY_REPORTED");
        assertThat(reports("OPEN")).isEqualTo(1);
    }

    @Test
    void aReporterMayReportTheSameCommentAgainOnceTheEarlierReportWasDecided() {
        seed();
        UUID first = openReportRow();
        moderation.resolve(adminA, first, Decision.DISMISS, "not abusive");

        reportService.report(reporter, true, comment, new ReportCommentRequest("still abusive"));

        // The index is partial (WHERE status = 'OPEN'), so a decided report does not block a new one.
        assertThat(reports("DISMISSED")).isEqualTo(1);
        assertThat(reports("OPEN")).isEqualTo(1);
    }

    // ------------------------------------------------------------------ two administrators on one report

    @Test
    void anAdministratorQueuedBehindAnUncommittedDecisionLosesOnTheVersionAndCausesNoSideEffect() throws Exception {
        seed();
        UUID report = openReportRow();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        AtomicReference<Future<?>> second = new AtomicReference<>();
        try {
            // A decides (the UPDATE is flushed, not committed). B loaded the report as OPEN and its own UPDATE now
            // waits for the row. After A commits, B's UPDATE matches no row at version 0.
            holdLockUntilCompetitorWaits(() -> {
                moderation.resolve(adminA, report, Decision.REMOVE_CONTENT, "insult");
                second.set(pool.submit(() -> moderation.resolve(adminB, report, Decision.DISMISS, "fine")));
            }, "update content_reports");

            assertThatThrownBy(() -> second.get().get(TIMEOUT.toSeconds(), TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .satisfies(e -> {
                        assertThat(codeOf(e.getCause())).isEqualTo("REPORT_ALREADY_RESOLVED");
                        assertThat(((ApiException) e.getCause()).getStatus().value()).isEqualTo(409);
                    });
        } finally {
            pool.shutdownNow();
        }

        // The winner's decision is stored exactly once, with exactly one trace of it.
        assertThat(jdbc.queryForObject("SELECT status FROM content_reports WHERE id = ?", String.class, report))
                .isEqualTo("RESOLVED");
        assertThat(jdbc.queryForObject("SELECT resolved_by FROM content_reports WHERE id = ?", UUID.class, report))
                .isEqualTo(adminA);
        assertThat(jdbc.queryForObject("SELECT version FROM content_reports WHERE id = ?", Long.class, report))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("SELECT status FROM comments WHERE id = ?", String.class, comment))
                .isEqualTo("REMOVED");
        assertThat(audits(report)).isEqualTo(1);
        assertThat(notifications(reporter, "REPORT_RESOLVED")).isEqualTo(1);
        assertThat(notifications(author, "COMMENT_REMOVED")).isEqualTo(1);
    }

    @Test
    void twoAdministratorsDecidingAtOnceGiveOneWinnerAndOneConflict() {
        seed();
        UUID report = openReportRow();

        List<Callable<ContentReportView>> tasks = List.of(
                () -> moderation.resolve(adminA, report, Decision.REMOVE_CONTENT, "insult"),
                () -> moderation.resolve(adminB, report, Decision.DISMISS, "fine"));
        List<Outcome<ContentReportView>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

        assertThat(outcomes.stream().filter(Outcome::succeeded).count()).isEqualTo(1);
        Outcome<ContentReportView> loser = outcomes.stream().filter(o -> !o.succeeded()).findFirst().orElseThrow();
        assertThat(codeOf(loser.error())).isEqualTo("REPORT_ALREADY_RESOLVED");
        assertThat(audits(report)).isEqualTo(1);
        assertThat(notifications(reporter, "REPORT_RESOLVED")).isEqualTo(1);
        assertThat(reports("OPEN")).isZero();
    }

    @Test
    void aDecidedReportCannotBeDecidedAgainAndNothingIsRepeated() {
        seed();
        UUID report = openReportRow();
        moderation.resolve(adminA, report, Decision.DISMISS, "fine");

        assertThatThrownBy(() -> moderation.resolve(adminB, report, Decision.REMOVE_CONTENT, "too late"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo("REPORT_ALREADY_RESOLVED"));

        assertThat(jdbc.queryForObject("SELECT status FROM content_reports WHERE id = ?", String.class, report))
                .isEqualTo("DISMISSED");
        assertThat(jdbc.queryForObject("SELECT status FROM comments WHERE id = ?", String.class, comment))
                .as("the second call did not remove the comment").isEqualTo("VISIBLE");
        assertThat(audits(report)).isEqualTo(1);
        assertThat(notifications(reporter, "REPORT_RESOLVED")).isEqualTo(1);
    }
}
