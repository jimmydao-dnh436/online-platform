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

    /** 403 ACCOUNT_LOCKED. Thrown by: LoginService, only after the password was verified. */
    static ApiException accountLocked() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Account is locked");
    }
}
