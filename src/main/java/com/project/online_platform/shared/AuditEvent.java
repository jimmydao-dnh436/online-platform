package com.project.online_platform.shared;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * An administrative action that must appear in the audit log (FR-ADM-09, BR-ADM-01).
 * Any module may publish it inside a {@code @Transactional} method; the admin module stores it after commit.
 * Never put passwords, tokens or file contents in {@code details} (BR-ADM-01).
 *
 * @param actorId    the acting user, {@code null} for a system action
 * @param action     upper-case verb, e.g. ACCOUNT_LOCKED, COURSE_HIDDEN, REPORT_RESOLVED
 * @param targetType ACCOUNT, COURSE, REPORT, ...
 * @param targetId   id of the target
 * @param reason     reason given by the actor, may be {@code null}
 * @param details    small extra values (before / after), may be empty
 */
public record AuditEvent(
        UUID actorId,
        String action,
        String targetType,
        String targetId,
        String reason,
        Map<String, String> details,
        Instant occurredAt) {

    public AuditEvent {
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(targetType, "targetType");
        Objects.requireNonNull(targetId, "targetId");
        details = details == null ? Map.of() : Map.copyOf(details);
        occurredAt = occurredAt == null ? Instant.now() : occurredAt;
    }
}
