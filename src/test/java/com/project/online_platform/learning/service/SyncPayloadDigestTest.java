package com.project.online_platform.learning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;

/** The payload digest is a pure function, so it is checked table-style (Go: a table-driven test). */
class SyncPayloadDigestTest {

    private static final UUID OPERATION = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID COURSE = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID LESSON = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final Instant AT = Instant.parse("2026-10-18T10:00:00Z");

    private static SyncOperation save(UUID course, UUID lesson, Instant at, Integer seconds, Integer percent) {
        return new SyncOperation(OPERATION, SyncOperationType.SAVE_POSITION.name(), course, lesson, seconds, percent, at);
    }

    private static SyncOperation complete(Integer seconds, Integer percent) {
        return new SyncOperation(OPERATION, SyncOperationType.COMPLETE_LESSON.name(), COURSE, LESSON, seconds, percent, AT);
    }

    private static String digestOf(SyncOperation op) {
        return SyncPayloadDigest.digest(op, SyncOperationType.valueOf(op.type()));
    }

    @Test
    void matchesKnownSha256VectorsOfTheDocumentedText() {
        // Expected values were produced outside this code base with SHA-256 over the documented text:
        // type|courseId|lessonId|recordedAt|positionSeconds|positionPercent
        assertThat(digestOf(save(COURSE, LESSON, AT, 120, null)))
                .isEqualTo("ee79a5ba9777d19da7c0ec4d5d807decc19d6175cb676c67f9bbf24e28b6a687");
        assertThat(digestOf(complete(null, null)))
                .isEqualTo("98fadd7c6aa11f9ca7af74aef1a1c309396d3329bd8e533b4c5202d8687e7256");
    }

    @Test
    void isSixtyFourLowercaseHexCharacters() {
        assertThat(digestOf(save(COURSE, LESSON, AT, 120, 50))).matches("[0-9a-f]{64}");
    }

    @ParameterizedTest(name = "the instant written as {0} gives the digest of {1}")
    @CsvSource({
            "2026-10-18T10:00:00.000Z, 2026-10-18T10:00:00Z",
            "2026-10-18T10:00:00.000000000Z, 2026-10-18T10:00:00Z",
            "2026-10-18T17:00:00+07:00, 2026-10-18T10:00:00Z",
            "2026-10-18T10:00:00.250Z, 2026-10-18T10:00:00.25Z"
    })
    void theSameInstantWrittenWithAnotherPrecisionOrOffsetGivesTheSameDigest(String written, String reference) {
        Instant a = OffsetDateTime.parse(written).toInstant();
        Instant b = OffsetDateTime.parse(reference).toInstant();
        assertThat(digestOf(save(COURSE, LESSON, a, 120, null))).isEqualTo(digestOf(save(COURSE, LESSON, b, 120, null)));
    }

    static Stream<Arguments> changesOfARelevantField() {
        return Stream.of(
                Arguments.of("course", save(UUID.fromString("33333333-3333-4333-8333-333333333333"), LESSON, AT, 120, null)),
                Arguments.of("lesson", save(COURSE, UUID.fromString("44444444-4444-4444-8444-444444444444"), AT, 120, null)),
                Arguments.of("recordedAt", save(COURSE, LESSON, AT.plusSeconds(1), 120, null)),
                Arguments.of("recordedAt by one nanosecond", save(COURSE, LESSON, AT.plusNanos(1), 120, null)),
                Arguments.of("positionSeconds", save(COURSE, LESSON, AT, 121, null)),
                Arguments.of("positionSeconds removed", save(COURSE, LESSON, AT, null, 20)),
                Arguments.of("positionPercent added", save(COURSE, LESSON, AT, 120, 0)),
                Arguments.of("seconds moved into percent", save(COURSE, LESSON, AT, null, 120)),
                Arguments.of("type", complete(null, null)));
    }

    @ParameterizedTest(name = "changing the {0} changes the digest")
    @MethodSource("changesOfARelevantField")
    void everyRelevantFieldChangesTheDigest(String changed, SyncOperation other) {
        assertThat(digestOf(other)).isNotEqualTo(digestOf(save(COURSE, LESSON, AT, 120, null)));
    }

    @ParameterizedTest(name = "COMPLETE_LESSON ignores positionSeconds={0} positionPercent={1}")
    @CsvSource(nullValues = "null", value = { "null, null", "5, null", "null, 7", "600, 100" })
    void positionFieldsAreIrrelevantToCompleteLesson(Integer seconds, Integer percent) {
        assertThat(digestOf(complete(seconds, percent))).isEqualTo(digestOf(complete(null, null)));
    }
}
