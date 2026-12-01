package com.project.online_platform.user.dto;

import static com.project.online_platform.user.dto.AuthValidation.EMAIL_MAX_LENGTH;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ForgotPasswordRequest(
        @NotBlank @Email @Size(max = EMAIL_MAX_LENGTH) String email) {
}