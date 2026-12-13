package com.project.online_platform.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.AdditionalAnswers;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;

import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.learning.repository.SyncOperationRepository;
import com.project.online_platform.learning.service.OfflineSyncService;
import com.project.online_platform.learning.service.StudyService;
import com.project.online_platform.learning.service.SyncTestWiring;
import com.project.online_platform.support.ConcurrentRunner;
import com.project.online_platform.support.ConcurrentRunner.Outcome;
import com.project.online_platform.support.PostgresIntegrationTest;

/**
 * OFF-01 on a real PostgreSQL: the (user_id, operation_id) primary key, the payload digest constraint, and the real
 * {@link OfflineSyncService} with the real repositories, transactions and Course adapter. A mock cannot prove any of
 * this, so everything is asserted on the rows that were stored.
 * <p>
 * Every test seeds its own users and course with random values and removes them in {@link #removeSeededRows()}. There
 * is deliberately no class-level {@code @Transactional}: a rollback would hide whether the commits and the primary key
 * really behave as claimed.
 */
class SyncReceiptPostgresTest extends PostgresIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(60);
    private static final int RACE_ROUNDS = 10;
    /** Whole seconds in the past, so storing it in a TIMESTAMPTZ column and reading it back is exact. */
    private static final Instant RECORDED_AT = Instant.now().minus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
    private static final String VALID_DIGEST = "a".repeat(64);

    @Autowired
    private OfflineSyncService service;
    @Autowired
    private StudyService study;
    @Autowired
    private SyncOperationRepository receipts;
    @Autowired
    private ApplicationContext context;

    private final List<UUID> seededUsers = new ArrayList<>();
    private final List<UUID> seededCourses = new ArrayList<>();
    private final List<UUID> seededCategories = new ArrayList<>();

    /** A seeded course: one chapter with a 600 s video, then a text lesson. */
    private record Course(UUID id, UUID video, UUID text) {
    }

    @AfterEach
    void removeSeededRows() {
        // Courses first: they cascade to sections, lessons and enrolments (and lesson_progress below those).
        // Users last: they cascade to sync_operations and are referenced by courses and categories.
        deleteAll("DELETE FROM courses WHERE id = ?", seededCourses);
        deleteAll("DELETE FROM categories WHERE id = ?", seededCategories);
        deleteAll("DELETE FROM users WHERE id = ?", seededUsers);
    }

    private void deleteAll(String sql, List<UUID> ids) {
        ids.forEach(id -> jdbc.update(sql, id));
    }

    // ------------------------------------------------------------------ the schema itself

    @Test
    void theReceiptKeyIsTheAccountAndTheOperationId() {
        UUID a = seedUser();
        UUID b = seedUser();
        UUID operation = UUID.randomUUID();

        insertReceipt(a, operation, null);
        insertReceipt(b, operation, null); // the same id for another account is a different receipt

        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", operation)).isEqualTo(2);
        assertThatThrownBy(() -> insertReceipt(a, operation, null)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(count("SELECT count(*) FROM sync_operations WHERE operation_id = ?", operation)).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT pg_get_constraintdef(c.oid) FROM pg_constraint c
                WHERE c.conrelid = 'sync_operations'::regclass AND c.contype = 'p' AND c.conname = 'sync_operations_pkey'
                """, String.class)).isEqualTo("PRIMARY KEY (user_id, operation_id)");
        assertThat(count("SELECT count(*) FROM pg_indexes WHERE tablename = 'sync_operations' "
                + "AND indexname = 'idx_sync_operations_user'")).isEqualTo(1);
    }

    @Test
    void aStoredDigestMustBeSixtyFourLowercaseHexCharactersAndMayBeNull() {
        UUID user = seedUser();

        insertReceipt(user, UUID.randomUUID(), VALID_DIGEST);
        insertReceipt(user, UUID.randomUUID(), null);

        assertThat(count("SELECT count(*) FROM sync_operations WHERE user_id = ?", user)).isEqualTo(2);
    }

    @ParameterizedTest(name = "digest [{0}] is refused")
    @ValueSource(strings = { "A0000000000000000000000000000000000000000000000000000000000000AA", // uppercase
            "g000000000000000000000000000000000000000000000000000000000000000", // not hex
            "abc", // far too short
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", // 63 characters
            "" })
    void aMalformedDigestIsRefusedByTheDatabase(String digest) {
        UUID user = seedUser();

        assertThatThrownBy(() -> insertReceipt(user, UUID.randomUUID(), digest))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(count("SELECT count(*) FROM sync_operations WHERE user_id = ?", user)).isZero();
    }

    // ------------------------------------------------------------------ the real service, two accounts

    @Test
    void theSameIdFromTwoAccountsStaysIndependentAndNeverLeaksTheOthersOutcome() {
        Course course = seedCourse();
        UUID a = seedLearner(course);
        UUID b = seedLearner(course);
        UUID stranger = seedUser(); // not enrolled
        UUID operation = UUID.randomUUID();
        SyncOperation save = position(operation, course, 100);

        assertThat(only(a, save).status()).isEqualTo(Status.APPLIED);
        assertThat(only(b, save).status()).isEqualTo(Status.APPLIED); // applied for b, not answered from a's receipt
        Result strangers = only(stranger, save);

        assertThat(strangers.status()).isEqualTo(Status.REJECTED);
        assertThat(strangers.code()).isEqualTo("NOT_ENROLLED");
        assertThat(strangers.previousStatus()).isNull();
        assertThat(furthestSeconds(a, course.video())).isEqualTo(100);
        assertThat(furthestSeconds(b, course.video())).isEqualTo(100); // b's own progress row, written by b's own apply
        assertThat(count("""
                SELECT count(*) FROM lesson_progress p JOIN enrolments e ON e.id = p.enrolment_id WHERE e.user_id = ?
                """, stranger)).isZero();
        assertThat(receiptsOf(operation)).containsOnly(
                Map.entry(a, "APPLIED|null|" + expectedDigest(save)),
                Map.entry(b, "APPLIED|null|" + expectedDigest(save)),
                Map.entry(stranger, "REJECTED|NOT_ENROLLED|" + expectedDigest(save)));

        // Each account replays against its own receipt only.
        assertDuplicate(only(a, save), Status.APPLIED, null);
        assertDuplicate(only(b, save), Status.APPLIED, null);
        assertDuplicate(only(stranger, save), Status.REJECTED, "NOT_ENROLLED");
    }

    @Test
    void reusingAnIdWithAnotherPayloadIsRejectedAndLeavesTheReceiptAndProgressAlone() {
        Course course = seedCourse();
        UUID a = seedLearner(course);
        UUID operation = UUID.randomUUID();
        SyncOperation original = position(operation, course, 100);
        assertThat(only(a, original).status()).isEqualTo(Status.APPLIED);

        Result reused = only(a, position(operation, course, 500));

        assertThat(reused.status()).isEqualTo(Status.REJECTED);
        assertThat(reused.code()).isEqualTo("OPERATION_ID_REUSED");
        assertThat(furthestSeconds(a, course.video())).isEqualTo(100); // 500 s was not applied
        assertThat(receiptsOf(operation)).containsOnly(Map.entry(a, "APPLIED|null|" + expectedDigest(original)));
    }

    // ------------------------------------------------------------------ races on the receipt key

    @Test
    void twoRequestsWithTheSameKeyAndPayloadStoreOneReceiptAndTheOtherSeesDuplicate() {
        Course course = seedCourse();
        UUID user = seedLearnerWhoAlreadyCompleted(course);
        for (int round = 0; round < RACE_ROUNDS; round++) {
            UUID operation = UUID.randomUUID();
            SyncOperation op = complete(operation, course.id(), course.text());

            List<Outcome<Result>> outcomes = ConcurrentRunner.repeat(2, () -> only(user, op), TIMEOUT);

            assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).as("no exception escapes the service").isNull());
            assertThat(outcomes.stream().map(o -> o.value().status()).toList())
                    .containsExactlyInAnyOrder(Status.APPLIED, Status.DUPLICATE);
            assertThat(outcomes.stream().map(Outcome::value).filter(r -> r.status() == Status.DUPLICATE).findFirst()
                    .orElseThrow().previousStatus()).isEqualTo(Status.APPLIED);
            assertThat(receiptsOf(operation)).containsOnly(Map.entry(user, "APPLIED|null|" + expectedDigest(op)));
        }
        assertThat(count("SELECT count(*) FROM sync_operations WHERE user_id = ?", user)).isEqualTo(RACE_ROUNDS);
        assertThat(jdbc.queryForObject("SELECT version FROM enrolments WHERE user_id = ?", Long.class, user))
                .as("the enrolment row was never rewritten").isZero();
    }

    @Test
    void twoRequestsWithTheSameKeyAndDifferentPayloadsStoreOnlyTheWinnersReceipt() {
        Course course = seedCourse();
        UUID user = seedLearnerWhoAlreadyCompleted(course);
        Set<String> winners = new HashSet<>();
        for (int round = 0; round < RACE_ROUNDS; round++) {
            UUID operation = UUID.randomUUID();
            // Neither payload writes progress, so the only contention is on the receipt key:
            // a completes a lesson that is already completed (APPLIED), b targets a course the user is not in.
            SyncOperation a = complete(operation, course.id(), course.text());
            SyncOperation b = complete(operation, UUID.randomUUID(), UUID.randomUUID());

            List<Callable<Result>> tasks = List.of(() -> only(user, a), () -> only(user, b));

            List<Outcome<Result>> outcomes = ConcurrentRunner.run(tasks, TIMEOUT);

            assertThat(outcomes).allSatisfy(o -> assertThat(o.error()).as("no exception escapes the service").isNull());
            Map<UUID, String> stored = receiptsOf(operation);
            assertThat(stored).hasSize(1); // exactly one receipt
            String receipt = stored.get(user);
            boolean aWon = receipt.equals("APPLIED|null|" + expectedDigest(a));
            boolean bWon = receipt.equals("REJECTED|NOT_ENROLLED|" + expectedDigest(b));
            assertThat(aWon ^ bWon).as("the stored receipt is the digest and outcome of exactly one winner").isTrue();
            Result loser = outcomes.get(aWon ? 1 : 0).value();
            Result winner = outcomes.get(aWon ? 0 : 1).value();
            assertThat(loser.status()).isEqualTo(Status.REJECTED);
            assertThat(loser.code()).isEqualTo("OPERATION_ID_REUSED"); // never DUPLICATE for a different payload
            assertThat(winner.status()).isEqualTo(aWon ? Status.APPLIED : Status.REJECTED);
            winners.add(aWon ? "a" : "b");
        }
        assertThat(winners).isNotEmpty();
    }

    /**
     * The service sees no receipt at its first lookup although a concurrent request already committed one, so its
     * insert fails on the real primary key and the real exception translation path runs. The in-process race above
     * reaches this path only by chance; here it is forced.
     */
    @Test
    void losingTheInsertToTheSamePayloadAnswersDuplicateOfTheWinnersStoredOutcome() {
        Course course = seedCourse();
        UUID user = seedLearnerWhoAlreadyCompleted(course);
        UUID operation = UUID.randomUUID();
        SyncOperation op = complete(operation, course.id(), course.text());
        jdbc.update("INSERT INTO sync_operations (operation_id, user_id, type, result, code, payload_digest, processed_at) "
                + "VALUES (?, ?, 'COMPLETE_LESSON', 'IGNORED', NULL, ?, now())", operation, user, expectedDigest(op));

        Result result = blindFirstLookup().sync(user, List.of(op)).results().get(0);

        assertDuplicate(result, Status.IGNORED, null); // the winner's outcome, not this request's own APPLIED
        assertThat(receiptsOf(operation)).containsOnly(Map.entry(user, "IGNORED|null|" + expectedDigest(op)));
    }

    @Test
    void losingTheInsertToADifferentPayloadIsRejectedAsReused() {
        Course course = seedCourse();
        UUID user = seedLearnerWhoAlreadyCompleted(course);
        UUID operation = UUID.randomUUID();
        SyncOperation winnersPayload = complete(operation, UUID.randomUUID(), UUID.randomUUID());
        SyncOperation mine = complete(operation, course.id(), course.text());
        jdbc.update("INSERT INTO sync_operations (operation_id, user_id, type, result, code, payload_digest, processed_at) "
                + "VALUES (?, ?, 'COMPLETE_LESSON', 'REJECTED', 'NOT_ENROLLED', ?, now())", operation, user,
                expectedDigest(winnersPayload));

        Result result = blindFirstLookup().sync(user, List.of(mine)).results().get(0);

        assertThat(result.status()).isEqualTo(Status.REJECTED);
        assertThat(result.code()).isEqualTo("OPERATION_ID_REUSED");
        assertThat(receiptsOf(operation))
                .containsOnly(Map.entry(user, "REJECTED|NOT_ENROLLED|" + expectedDigest(winnersPayload)));
    }

    /** A service whose first receipt lookup misses (as when the winner commits a moment later) and then sees the table. */
    private OfflineSyncService blindFirstLookup() {
        SyncOperationRepository delegating = mock(SyncOperationRepository.class, AdditionalAnswers.delegatesTo(receipts));
        doReturn(Optional.empty()).doAnswer(AdditionalAnswers.delegatesTo(receipts)).when(delegating).findById(any());
        return SyncTestWiring.serviceWithLookups(context, study, delegating);
    }

    // ------------------------------------------------------------------ operations and assertions

    private Result only(UUID user, SyncOperation op) {
        return service.sync(user, List.of(op)).results().get(0);
    }

    private static SyncOperation position(UUID operation, Course course, int seconds) {
        return new SyncOperation(operation, SyncOperationType.SAVE_POSITION.name(), course.id(), course.video(), seconds,
                null, RECORDED_AT);
    }

    private static SyncOperation complete(UUID operation, UUID course, UUID lesson) {
        return new SyncOperation(operation, SyncOperationType.COMPLETE_LESSON.name(), course, lesson, null, null,
                RECORDED_AT);
    }

    private static void assertDuplicate(Result result, Status previous, String code) {
        assertThat(result.status()).isEqualTo(Status.DUPLICATE);
        assertThat(result.previousStatus()).isEqualTo(previous);
        assertThat(result.code()).isEqualTo(code);
    }

    /** The receipts of one operation id as {@code user -> "result|code|digest"}, read straight from the table. */
    private Map<UUID, String> receiptsOf(UUID operation) {
        Map<UUID, String> rows = new HashMap<>();
        jdbc.query("SELECT user_id, result, code, payload_digest FROM sync_operations WHERE operation_id = ?",
                rs -> {
                    rows.put(rs.getObject("user_id", UUID.class),
                            rs.getString("result") + "|" + rs.getString("code") + "|" + rs.getString("payload_digest"));
                }, operation);
        return rows;
    }

    private int furthestSeconds(UUID user, UUID lesson) {
        return jdbc.queryForObject("""
                SELECT p.furthest_seconds FROM lesson_progress p JOIN enrolments e ON e.id = p.enrolment_id
                WHERE e.user_id = ? AND p.lesson_id = ?
                """, Integer.class, user, lesson);
    }

    private int count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    private void insertReceipt(UUID user, UUID operation, String digest) {
        jdbc.update("INSERT INTO sync_operations (operation_id, user_id, type, result, code, payload_digest, processed_at) "
                + "VALUES (?, ?, 'SAVE_POSITION', 'APPLIED', NULL, ?, now())", operation, user, digest);
    }

    /**
     * Independent statement of the documented digest, so the test fails if the service and the documentation drift
     * apart: SHA-256 of {@code type|courseId|lessonId|recordedAt|seconds|percent}.
     */
    private static String expectedDigest(SyncOperation op) {
        boolean position = SyncOperationType.SAVE_POSITION.name().equals(op.type());
        String canonical = String.join("|", op.type(), op.courseId().toString(), op.lessonId().toString(),
                op.recordedAt().toString(), position && op.positionSeconds() != null ? op.positionSeconds().toString() : "",
                position && op.positionPercent() != null ? op.positionPercent().toString() : "");
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ seeding (test-only random data)

    private static String randomSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private static OffsetDateTime now() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    private UUID seedUser() {
        UUID id = UUID.randomUUID();
        String name = "sync" + randomSuffix();
        jdbc.update("INSERT INTO users (id, username, email, display_name, password_hash) VALUES (?, ?, ?, ?, ?)", id,
                name, name + "@example.test", "Sync test", "not-a-real-hash");
        seededUsers.add(id);
        return id;
    }

    private Course seedCourse() {
        UUID instructor = seedUser();
        UUID category = UUID.randomUUID();
        jdbc.update("INSERT INTO categories (id, title, status, slug, created_at, created_by) VALUES (?, ?, 'PRIVATE', ?, ?, ?)",
                category, "Sync test", "sync-cat-" + randomSuffix(), now(), instructor);
        seededCategories.add(category);
        UUID courseId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO courses (id, category_id, instructor_id, title, slug, level, status, created_at, updated_at, published_at)
                VALUES (?, ?, ?, 'Sync test', ?, 'BEGINNER', 'PUBLISHED', ?, ?, ?)
                """, courseId, category, instructor, "sync-course-" + randomSuffix(), now(), now(), now());
        seededCourses.add(courseId);
        UUID section = UUID.randomUUID();
        jdbc.update("INSERT INTO sections (id, course_id, title, position) VALUES (?, ?, 'Chapter 1', 1)", section, courseId);
        UUID video = UUID.randomUUID();
        UUID text = UUID.randomUUID();
        insertLesson(video, section, "VIDEO", 600, 1);
        insertLesson(text, section, "TEXT", null, 2);
        return new Course(courseId, video, text);
    }

    private void insertLesson(UUID id, UUID section, String contentType, Integer durationSeconds, int position) {
        jdbc.update("INSERT INTO lessons (id, id_section, title, content_type, duration_seconds, position) "
                + "VALUES (?, ?, 'Lesson', ?, ?, ?)", id, section, contentType, durationSeconds, position);
    }

    private UUID seedLearner(Course course) {
        UUID user = seedUser();
        insertEnrolment(UUID.randomUUID(), user, course.id(), null, null);
        return user;
    }

    /**
     * An enrolled learner who already completed the text lesson and whose "last accessed" time is newer than
     * {@link #RECORDED_AT}: completing that lesson again changes nothing, so concurrent copies of the same operation
     * contend only on the receipt key and not on the enrolment's optimistic lock.
     */
    private UUID seedLearnerWhoAlreadyCompleted(Course course) {
        UUID user = seedUser();
        UUID enrolment = UUID.randomUUID();
        insertEnrolment(enrolment, user, course.id(), course.text(), now());
        jdbc.update("INSERT INTO lesson_progress (id, enrolment_id, lesson_id, completed_at) VALUES (?, ?, ?, ?)",
                UUID.randomUUID(), enrolment, course.text(), now());
        return user;
    }

    private void insertEnrolment(UUID id, UUID user, UUID course, UUID lastLesson, OffsetDateTime lastAccessedAt) {
        jdbc.update("INSERT INTO enrolments (id, user_id, course_id, status, last_lesson_id, last_accessed_at, enrolled_at) "
                + "VALUES (?, ?, ?, 'ACTIVE', ?, ?, ?)", id, user, course, lastLesson, lastAccessedAt, now());
    }
}
