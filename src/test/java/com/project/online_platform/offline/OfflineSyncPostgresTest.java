package com.project.online_platform.offline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Real PostgreSQL behind the real HTTP layer for {@code POST /api/v1/offline/sync}: replaying an offline attempt, the
 * enrolment check per item, a batch that mixes good and bad items, and the score bounds. Each item is recorded in its
 * own transaction, so a refused or failed item must never take the other items of the batch with it.
 */
@AutoConfigureMockMvc
class OfflineSyncPostgresTest extends HttpPostgresTestBase {

    private static final String STARTED = "2026-01-01T10:00:00Z";
    private static final String COMPLETED = "2026-01-01T10:20:00Z";

    /** Status and body of one sync call. */
    private record Reply(int status, String body) {
        String itemStatus(int index) {
            return JsonPath.read(body, "$.results[" + index + "].status");
        }

        String itemCode(int index) {
            return JsonPath.read(body, "$.results[" + index + "].code");
        }

        String itemAttempt(int index) {
            return JsonPath.read(body, "$.results[" + index + "].attemptId");
        }
    }

    private static String item(UUID localAttemptId, UUID assessment, String score) {
        return "{\"localAttemptId\":" + (localAttemptId == null ? "null" : "\"" + localAttemptId + "\"")
                + ",\"assessmentId\":\"" + assessment + "\",\"score\":" + score
                + ",\"startedAt\":\"" + STARTED + "\",\"completedAt\":\"" + COMPLETED + "\"}";
    }

    private Reply sync(UUID student, String... items) throws Exception {
        var response = mvc.perform(post("/api/v1/offline/sync")
                        .header(HttpHeaders.AUTHORIZATION, bearer(student))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[" + String.join(",", items) + "]}"))
                .andReturn().getResponse();
        return new Reply(response.getStatus(), response.getContentAsString());
    }

    private int attemptsOf(UUID student) {
        return count("SELECT count(*) FROM assessment_attempts WHERE student_id = ?", student);
    }

    /** A course with a PRACTICE quiz worth 10 points, and a student enrolled in it. */
    private record Fixture(UUID owner, UUID student, UUID course, UUID practice) {
    }

    private Fixture seedEnrolledStudent() {
        UUID owner = seedUser();
        UUID student = seedUser();
        UUID course = seedCourse(owner);
        enrol(student, course);
        UUID practice = seedAssessment(course, owner, "PRACTICE", null, null);
        seedQuestion(practice, 1, "MULTIPLE_CHOICE", "A", "10.00");
        return new Fixture(owner, student, course, practice);
    }

    // ------------------------------------------------------------------ replay

    @Test
    void replayingTheSameLocalAttemptIdOneAfterAnotherCreatesOneAttemptAndReportsDuplicate() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID local = UUID.randomUUID();

        Reply first = sync(f.student(), item(local, f.practice(), "7"));
        Reply second = sync(f.student(), item(local, f.practice(), "7"));

        assertThat(first.status()).isEqualTo(200);
        assertThat(first.itemStatus(0)).isEqualTo("APPLIED");
        assertThat(second.status()).isEqualTo(200);
        assertThat(second.itemStatus(0)).isEqualTo("DUPLICATE");
        assertThat(second.itemAttempt(0)).isEqualTo(first.itemAttempt(0));
        assertThat(attemptsOf(f.student())).isEqualTo(1);
        // The client's own score is never stored as an official grade.
        assertThat(jdbc.queryForObject("SELECT score FROM assessment_attempts WHERE student_id = ?", Object.class,
                f.student())).isNull();
    }

    @Test
    void theSameLocalAttemptIdTwiceInOneBatchCreatesOneAttempt() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID local = UUID.randomUUID();

        Reply reply = sync(f.student(), item(local, f.practice(), "7"), item(local, f.practice(), "7"));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.itemStatus(0)).isEqualTo("APPLIED");
        assertThat(reply.itemStatus(1)).isEqualTo("DUPLICATE");
        assertThat(attemptsOf(f.student())).isEqualTo(1);
    }

    @Test
    void replayingTheSameLocalAttemptIdAtTheSameTimeNeverCreatesASecondAttempt() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID local = UUID.randomUUID();

        List<Outcome<Reply>> outcomes = ConcurrentRunner.repeat(2, () -> sync(f.student(),
                item(local, f.practice(), "7")), TIMEOUT);

        outcomes.forEach(o -> assertThat(o.succeeded()).as("sync: %s", o.error()).isTrue());
        // The unique index (student, local attempt id) decides. The request that loses either sees the winner's row
        // (DUPLICATE) or hits the key itself and is told to retry (409 CONCURRENT_UPDATE): never a 500, never a 2nd row.
        assertThat(outcomes.stream().map(o -> o.value().status()).toList())
                .allSatisfy(status -> assertThat(status).isIn(200, 409));
        long applied = outcomes.stream().filter(o -> o.value().status() == 200)
                .filter(o -> "APPLIED".equals(o.value().itemStatus(0))).count();
        assertThat(applied).isLessThanOrEqualTo(1);
        assertThat(attemptsOf(f.student())).isEqualTo(1);

        // A retry of the same item now reports the stored attempt.
        assertThat(sync(f.student(), item(local, f.practice(), "7")).itemStatus(0)).isEqualTo("DUPLICATE");
    }

    @Test
    void aLocalAttemptIdIsScopedToTheStudentSoTwoStudentsMayUseTheSameValue() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID other = seedUser();
        enrol(other, f.course());
        UUID local = UUID.randomUUID();

        assertThat(sync(f.student(), item(local, f.practice(), "1")).itemStatus(0)).isEqualTo("APPLIED");
        assertThat(sync(other, item(local, f.practice(), "1")).itemStatus(0)).isEqualTo("APPLIED");

        assertThat(count("SELECT count(*) FROM assessment_attempts WHERE local_attempt_id = ?", local)).isEqualTo(2);
    }

    // ------------------------------------------------------------------ enrolment and batch isolation

    @Test
    void anItemOfACourseTheStudentIsNotEnrolledInIsRejectedAndTheEnrolledItemsAreStillApplied() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID otherOwner = seedUser();
        UUID otherCourse = seedCourse(otherOwner);
        UUID foreign = seedAssessment(otherCourse, otherOwner, "PRACTICE", null, null);
        seedQuestion(foreign, 1, "MULTIPLE_CHOICE", "A", "10.00");

        Reply reply = sync(f.student(),
                item(UUID.randomUUID(), f.practice(), "5"),
                item(UUID.randomUUID(), foreign, "5"),
                item(UUID.randomUUID(), f.practice(), "6"));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.itemStatus(0)).isEqualTo("APPLIED");
        assertThat(reply.itemStatus(1)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(1)).isEqualTo("NOT_ENROLLED");
        assertThat(reply.itemStatus(2)).isEqualTo("APPLIED");
        assertThat(attemptsOf(f.student())).isEqualTo(2);
        assertThat(count("SELECT count(*) FROM assessment_attempts WHERE assessment_id = ?", foreign)).isZero();
    }

    @Test
    void aUserWhoIsNotEnrolledAnywhereHasEveryItemRejectedAndNothingStored() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID outsider = seedUser();

        Reply reply = sync(outsider, item(UUID.randomUUID(), f.practice(), "5"),
                item(UUID.randomUUID(), f.practice(), "5"));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.itemStatus(0)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(0)).isEqualTo("NOT_ENROLLED");
        assertThat(reply.itemStatus(1)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(1)).isEqualTo("NOT_ENROLLED");
        assertThat(attemptsOf(outsider)).isZero();
    }

    @Test
    void gradedUnpublishedAndUnknownAssessmentsAreRejectedPerItemWithoutAffectingTheOthers() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID graded = seedAssessment(f.course(), f.owner(), "GRADED", 1, null);
        seedQuestion(graded, 1, "MULTIPLE_CHOICE", "A", "10.00");
        UUID draft = seedAssessment(f.course(), f.owner(), "PRACTICE", null, null);
        jdbc.update("UPDATE assessments SET status = 'DRAFT' WHERE id = ?", draft);

        Reply reply = sync(f.student(),
                item(UUID.randomUUID(), graded, "5"),
                item(UUID.randomUUID(), draft, "5"),
                item(UUID.randomUUID(), UUID.randomUUID(), "5"),
                item(UUID.randomUUID(), f.practice(), "5"));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.itemCode(0)).isEqualTo("OFFLINE_GRADED_SUBMISSION_FORBIDDEN");
        assertThat(reply.itemCode(1)).isEqualTo("ASSESSMENT_NOT_PUBLISHED");
        assertThat(reply.itemCode(2)).isEqualTo("ASSESSMENT_NOT_FOUND");
        assertThat(reply.itemStatus(3)).isEqualTo("APPLIED");
        assertThat(attemptsOf(f.student())).isEqualTo(1);
    }

    // ------------------------------------------------------------------ score bounds

    @Test
    void aScoreOutsideZeroToTotalPointsIsRejectedAndTheBoundariesAreAccepted() throws Exception {
        Fixture f = seedEnrolledStudent(); // total points: 10.00

        Reply reply = sync(f.student(),
                item(UUID.randomUUID(), f.practice(), "-0.01"),
                item(UUID.randomUUID(), f.practice(), "10.01"),
                item(UUID.randomUUID(), f.practice(), "0"),
                item(UUID.randomUUID(), f.practice(), "10"),
                item(UUID.randomUUID(), f.practice(), "null"));

        assertThat(reply.status()).isEqualTo(200);
        assertThat(reply.itemStatus(0)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(0)).isEqualTo("INVALID_SCORE");
        assertThat(reply.itemStatus(1)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(1)).isEqualTo("INVALID_SCORE");
        assertThat(reply.itemStatus(2)).isEqualTo("APPLIED");
        assertThat(reply.itemStatus(3)).isEqualTo("APPLIED");
        // A missing score is allowed: the server never trusts the client's score anyway.
        assertThat(reply.itemStatus(4)).isEqualTo("APPLIED");
        assertThat(attemptsOf(f.student())).isEqualTo(3);
    }

    @Test
    void anItemCompletedBeforeItStartedIsRejected() throws Exception {
        Fixture f = seedEnrolledStudent();
        String backwards = "{\"localAttemptId\":\"" + UUID.randomUUID() + "\",\"assessmentId\":\"" + f.practice()
                + "\",\"score\":1,\"startedAt\":\"" + COMPLETED + "\",\"completedAt\":\"" + STARTED + "\"}";

        Reply reply = sync(f.student(), backwards);

        assertThat(reply.itemStatus(0)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(0)).isEqualTo("INVALID_TIMESTAMPS");
        assertThat(attemptsOf(f.student())).isZero();
    }

    // ------------------------------------------------------------------ fixes of batch 1

    @Test
    void anItemWithoutALocalAttemptIdIsRejectedSoARetryCannotStackUpAttempts() throws Exception {
        Fixture f = seedEnrolledStudent();

        // Without the client-side id there is nothing to de-duplicate on, so every resend would add one more attempt.
        Reply first = sync(f.student(), item(null, f.practice(), "7"));
        Reply second = sync(f.student(), item(null, f.practice(), "7"), item(UUID.randomUUID(), f.practice(), "7"));

        assertThat(first.status()).isEqualTo(200);
        assertThat(first.itemStatus(0)).isEqualTo("REJECTED");
        assertThat(first.itemCode(0)).isEqualTo("LOCAL_ATTEMPT_ID_REQUIRED");
        assertThat(second.itemStatus(0)).isEqualTo("REJECTED");
        // The batch is not rolled back as a whole: the well-formed item next to it is still applied.
        assertThat(second.itemStatus(1)).isEqualTo("APPLIED");
        assertThat(attemptsOf(f.student())).isEqualTo(1);
    }

    @Test
    void anOfflinePracticeRecordDoesNotUseUpTheOnlineAttemptLimitOfThePracticeQuiz() throws Exception {
        Fixture f = seedEnrolledStudent();
        UUID limited = seedAssessment(f.course(), f.owner(), "PRACTICE", 1, null);
        seedQuestion(limited, 1, "MULTIPLE_CHOICE", "A", "10.00");

        assertThat(sync(f.student(), item(UUID.randomUUID(), limited, "5")).itemStatus(0)).isEqualTo("APPLIED");
        assertThat(sync(f.student(), item(UUID.randomUUID(), limited, "5")).itemStatus(0)).isEqualTo("APPLIED");

        // The limit protects online attempts. Offline records are only history, so the student can still start one.
        var started = mvc.perform(post("/api/v1/assessments/{id}/attempts", limited)
                        .header(HttpHeaders.AUTHORIZATION, bearer(f.student())))
                .andReturn().getResponse();
        assertThat(started.getStatus()).isEqualTo(201);
    }

    @Test
    void anItemCompletedMoreThanFiveMinutesInTheFutureIsRejected() throws Exception {
        Fixture f = seedEnrolledStudent();
        String future = java.time.Instant.now().plus(java.time.Duration.ofDays(1)).toString();
        String slightlyAhead = java.time.Instant.now().plus(java.time.Duration.ofMinutes(1)).toString();
        String tooFar = "{\"localAttemptId\":\"" + UUID.randomUUID() + "\",\"assessmentId\":\"" + f.practice()
                + "\",\"score\":1,\"startedAt\":\"" + STARTED + "\",\"completedAt\":\"" + future + "\"}";
        String withinSkew = "{\"localAttemptId\":\"" + UUID.randomUUID() + "\",\"assessmentId\":\"" + f.practice()
                + "\",\"score\":1,\"startedAt\":\"" + STARTED + "\",\"completedAt\":\"" + slightlyAhead + "\"}";

        Reply reply = sync(f.student(), tooFar, withinSkew);

        // A far-future timestamp would put the attempt at the top of every date-sorted history; a minute of clock
        // drift between the device and the server is normal and stays accepted.
        assertThat(reply.itemStatus(0)).isEqualTo("REJECTED");
        assertThat(reply.itemCode(0)).isEqualTo("TIMESTAMP_IN_FUTURE");
        assertThat(reply.itemStatus(1)).isEqualTo("APPLIED");
        assertThat(attemptsOf(f.student())).isEqualTo(1);
    }
}
