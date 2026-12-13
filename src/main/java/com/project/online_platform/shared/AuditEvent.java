package com.project.online_platform.shared;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * An administrative action that must appear in the audit log (FR-ADM-09, BR-ADM-01).
 * Any module may publish it inside a {@code @Transactional} method; the admin module stores it after commit.
 * Never put passwords, tokens or file contents in {@code details} (BR-ADM-01).
 *
 * @param actorId    the acting user; required, because {@code audit_entries.actor_id} is NOT NULL and there is no
 *                   system actor in the contract
 * @param action     one of {@link #ACTIONS}, the values the {@code audit_entries.action} CHECK accepts
 * @param targetType one of {@link #TARGET_TYPES}, the values the {@code audit_entries.target_type} CHECK accepts
 * @param targetId   id of the target, as the text form of a UUID
 * @param reason     reason given by the actor, may be {@code null}
 * @param details    small extra values (before / after), may be empty
 * <p>
 * The constructor rejects everything the table would refuse. Otherwise the listener would fail after commit and the
 * event would stay in {@code event_publication} for ever, retried and never stored.
 */
public record AuditEvent(
        UUID actorId,
        String action,
        String targetType,
        String targetId,
        String reason,
        Map<String, String> details,
        Instant occurredAt) {

    /** Mirror of the {@code audit_entries.action} CHECK constraint (V4, widened by V19). */
    public static final Set<String> ACTIONS = Set.of("ACCOUNT_LOCKED", "ACCOUNT_UNLOCKED", "COURSE_HIDDEN",
            "COURSE_RESTORED", "REPORT_RESOLVED", "REPORT_DISMISSED", "CATEGORY_CREATED",
            "CATEGORY_VISIBILITY_CHANGED");
    /** Mirror of the {@code audit_entries.target_type} CHECK constraint (V4, widened by V19). */
    public static final Set<String> TARGET_TYPES = Set.of("ACCOUNT", "COURSE", "REPORT", "CATEGORY");
    private static final int REASON_MAX = 500;
    private static final int DETAIL_KEY_MAX = 32;
    private static final int DETAIL_VALUE_MAX = 500;

    public AuditEvent {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(targetType, "targetType");
        Objects.requireNonNull(targetId, "targetId");
        if (!ACTIONS.contains(action)) {
            throw new IllegalArgumentException("Unknown audit action: " + action);
        }
        if (!TARGET_TYPES.contains(targetType)) {
            throw new IllegalArgumentException("Unknown audit target type: " + targetType);
        }
        try {
            UUID.fromString(targetId);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Audit targetId must be a UUID", ex);
        }
        if (reason != null && reason.trim().length() > REASON_MAX) {
            throw new IllegalArgumentException("Audit reason is longer than " + REASON_MAX + " characters");
        }
        if (details != null) {
            details.forEach((key, value) -> {
                if (key == null || key.length() > DETAIL_KEY_MAX
                        || (value != null && value.length() > DETAIL_VALUE_MAX)) {
                    throw new IllegalArgumentException("Audit detail key or value is too long");
                }
            });
        }
        details = details == null ? Map.of() : Map.copyOf(details);
        occurredAt = occurredAt == null ? Instant.now() : occurredAt;
    }
}
