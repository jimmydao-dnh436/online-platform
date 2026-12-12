package com.project.online_platform.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * An event the audit table would refuse must fail where it is published (and roll the publisher back), not later in
 * the after-commit listener, where it would stay in event_publication for ever.
 */
class AuditEventTest {

    private final UUID actor = UUID.randomUUID();
    private final String target = UUID.randomUUID().toString();

    private AuditEvent event(UUID actorId, String action, String type, String targetId, String reason) {
        return new AuditEvent(actorId, action, type, targetId, reason, Map.of(), null);
    }

    @Test
    void aValidEventIsAccepted() {
        AuditEvent event = event(actor, "CATEGORY_CREATED", "CATEGORY", target, "why");

        assertThat(event.occurredAt()).isNotNull();
        assertThat(event.details()).isEmpty();
    }

    @Test
    void theActorIsRequiredBecauseTheColumnIsNotNull() {
        assertThatThrownBy(() -> event(null, "COURSE_HIDDEN", "COURSE", target, null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("actorId");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "course_hidden", "CATEGORY_DELETED", "DROP TABLE" })
    void anActionOutsideTheCheckConstraintIsRejected(String action) {
        assertThatThrownBy(() -> event(actor, action, "COURSE", target, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("action");
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "category", "LESSON", "USER" })
    void aTargetTypeOutsideTheCheckConstraintIsRejected(String type) {
        assertThatThrownBy(() -> event(actor, "COURSE_HIDDEN", type, target, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("target type");
    }

    @Test
    void aTargetIdThatIsNotAUuidIsRejectedHere() {
        assertThatThrownBy(() -> event(actor, "COURSE_HIDDEN", "COURSE", "not-a-uuid", null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("UUID");
    }

    @Test
    void aReasonOrDetailLongerThanTheColumnsIsRejected() {
        assertThatThrownBy(() -> event(actor, "COURSE_HIDDEN", "COURSE", target, "x".repeat(501)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditEvent(actor, "COURSE_HIDDEN", "COURSE", target, null,
                Map.of("k", "v".repeat(501)), null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AuditEvent(actor, "COURSE_HIDDEN", "COURSE", target, null,
                Map.of("k".repeat(33), "v"), null)).isInstanceOf(IllegalArgumentException.class);
    }
}
