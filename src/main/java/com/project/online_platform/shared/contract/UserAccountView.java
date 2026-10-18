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

    public boolean isAdmin() {
        return "ADMIN".equals(platformRole);
    }
}
