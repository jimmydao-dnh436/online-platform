package com.project.online_platform.user.dto;

import static com.project.online_platform.user.dto.AuthValidation.PASSWORD_MESSAGE;
import static com.project.online_platform.user.dto.AuthValidation.PASSWORD_REGEX;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank @Size(max = 512) String resetToken,
        @NotBlank @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MESSAGE) String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[]";
    }
}