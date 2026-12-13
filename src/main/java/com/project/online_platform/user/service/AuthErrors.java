package com.project.online_platform.user.service;

import org.springframework.http.HttpStatus;

import com.project.online_platform.pkg.exception.ApiException;

/** The errors of the auth module, defined once so that every use case reports them identically. */
final class AuthErrors {

    private AuthErrors() {
    }

    /** 409 EMAIL_ALREADY_EXISTS. Thrown by: RegisterService (existence check and unique-index race). */
    static ApiException emailAlreadyExists() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email is already registered");
    }

    /** 409 USERNAME_ALREADY_EXISTS. Thrown by: RegisterService (existence check and unique-index race). */
    static ApiException usernameAlreadyExists() {
        return new ApiException(HttpStatus.CONFLICT, "USERNAME_ALREADY_EXISTS", "Username is already taken");
    }

    /**
     * 401 INVALID_CREDENTIALS. Thrown by: LoginService (unknown identifier, wrong password, or a password over 72 bytes).
     * One error for "unknown user" and "wrong password", so the response does not reveal which accounts exist.
     */
    static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                "Username/email or password is incorrect");
    }

    /** 403 ACCOUNT_LOCKED. Thrown by: LoginService (only after the password was verified) and RefreshService. */
    static ApiException accountLocked() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Account is locked");
    }

    /**
     * 401 INVALID_REFRESH_TOKEN. Thrown by: RefreshService when the token is unknown, expired, already used
     * (reuse) or belongs to a deleted account. One error for all of them, so the response does not tell an
     * attacker which of these cases applied.
     */
    static ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN",
                "Refresh token is invalid or expired");
    }

    /** 404 USER_NOT_FOUND. Thrown by: ProfileService when the token is valid but the account no longer exists. */
    static ApiException userNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User no longer exists");
    }

    /** 400 SAME_PASSWORD. Thrown by: ChangePasswordService when the new password matches the current one. */
    static ApiException samePassword() {
        return new ApiException(HttpStatus.BAD_REQUEST, "SAME_PASSWORD",
                "New password must be different from current password");
    }

    /**
     * 400 VALIDATION_ERROR. Thrown by: PasswordResetService when the new password is longer than BCrypt's 72
     * bytes. The request DTO already limits it, so this is a second line of defence for other callers.
     */
    static ApiException passwordTooLong() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "Password must be at most 72 bytes");
    }

    /** 400 INVALID_RESET_TOKEN. Thrown by: PasswordResetService when the reset token is unknown, expired, or already used. */
    static ApiException invalidResetToken() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN",
                "Reset token is invalid or has expired");
    }
}
