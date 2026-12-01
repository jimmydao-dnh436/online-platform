package com.project.online_platform.user.dto;

import static com.project.online_platform.user.dto.AuthValidation.PASSWORD_MESSAGE;
import static com.project.online_platform.user.dto.AuthValidation.PASSWORD_REGEX;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.aspectj.weaver.ast.Not;

/**
 * Body of {@code PUT /api/v1/auth/me/password}.
 */
public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank @Pattern(regexp = PASSWORD_REGEX,
                message = PASSWORD_MESSAGE) String newPassword) {
    /** Leaves the passwords out so that logging a request can never leak a credential. */
    @Override
    public String toString(){

        return "ChangePasswordRequest[]";
    }
}
