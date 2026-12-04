package com.project.online_platform.admin.dto;

import java.util.UUID;

/** Filters of GET /api/v1/admin/audit-log (FR-ADM-10); null = not filtered. */
public record AuditFilter(String action, UUID targetId) {
}
