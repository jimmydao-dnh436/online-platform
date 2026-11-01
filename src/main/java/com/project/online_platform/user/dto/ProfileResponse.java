package com.project.online_platform.user.dto;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;
import com.project.online_platform.user.model.UserEntity;

/**
 * Body of {@code GET /api/v1/auth/me}: the profile of the caller. It never contains the password hash
 * or any token.
 */
public record ProfileResponse(
        UUID id,
        String username,
        String email,
        String displayName,
        PlatformRole platformRole,
        AccountStatus status,
        Instant createdAt) {

    /** The entity stays inside the user module; only this copy of the safe fields leaves the service. */
    public static ProfileResponse from(UserEntity user) {
        return new ProfileResponse(user.getId(), user.getUsername(), user.getEmail(), user.getDisplayName(),
                user.getPlatformRole(), user.getStatus(), user.getCreatedAt());
    }
}
