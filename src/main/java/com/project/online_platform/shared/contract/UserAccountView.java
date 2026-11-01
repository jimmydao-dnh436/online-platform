package com.project.online_platform.shared.contract;

import java.time.Instant;
import java.util.UUID;

/**
 * Account data shown to an administrator (UC-ADM-01).
 *
 * @param platformRole USER or ADMIN
 * @param status       ACTIVE or LOCKED
 */
public record UserAccountView(
        UUID id,
        String username,
        String email,
        String displayName,
        String platformRole,
        String status,
        Instant createdAt) {

    /** Not a bean getter on purpose: it must not appear as an {@code admin} field in the JSON. */
    public boolean hasAdminRole() {
        return "ADMIN".equals(platformRole);
    }
}
