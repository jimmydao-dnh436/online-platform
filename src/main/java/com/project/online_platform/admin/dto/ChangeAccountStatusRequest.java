package com.project.online_platform.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of PATCH /api/v1/admin/users/{userId}/status (FR-ADM-02). */
public record ChangeAccountStatusRequest(@NotNull AccountStatus status, @Size(max = 500) String reason) {

    public enum AccountStatus {
        ACTIVE,
        LOCKED
    }
}
