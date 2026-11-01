package com.project.online_platform.user.dto;

import static com.project.online_platform.user.dto.AuthValidation.DISPLAY_NAME_MAX_LENGTH;
import static com.project.online_platform.user.dto.AuthValidation.EMAIL_MAX_LENGTH;
import static com.project.online_platform.user.dto.AuthValidation.PASSWORD_MESSAGE;
import static com.project.online_platform.user.dto.AuthValidation.PASSWORD_REGEX;
import static com.project.online_platform.user.dto.AuthValidation.USERNAME_MESSAGE;
import static com.project.online_platform.user.dto.AuthValidation.USERNAME_REGEX;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/register}. There is deliberately no role field:
 * a client can never choose its own platform role.
 */
public record RegisterRequest(
        @NotBlank @Pattern(regexp = USERNAME_REGEX, message = USERNAME_MESSAGE) String username,
        @NotBlank @Email @Size(max = EMAIL_MAX_LENGTH) String email,
        @NotBlank @Pattern(regexp = PASSWORD_REGEX, message = PASSWORD_MESSAGE) String password,
        @NotBlank @Size(max = DISPLAY_NAME_MAX_LENGTH) String displayName) {

    /** Leaves the password out so that logging a request can never leak it. */
    @Override
    public String toString() {
        return "RegisterRequest[username=" + username + ", email=" + email
                + ", displayName=" + displayName + "]";
    }
}
