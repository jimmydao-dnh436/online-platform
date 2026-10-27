package com.project.online_platform.admin.dto;

import java.time.Instant;
import java.util.UUID;

/** Filters of GET /api/v1/admin/audit-log (FR-ADM-10); null = not filtered. */
public record AuditFilter(UUID actorId, String action, String targetType, String targetId, Instant from, Instant to) {
}
