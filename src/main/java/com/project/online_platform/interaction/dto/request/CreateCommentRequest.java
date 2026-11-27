package com.project.online_platform.interaction.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** FR-INT-01 / FR-INT-02: post a root comment or reply to a root comment. */
public record CreateCommentRequest(
        @NotBlank @Size(max = 5000) String content,
        UUID parentCommentId) {
}
