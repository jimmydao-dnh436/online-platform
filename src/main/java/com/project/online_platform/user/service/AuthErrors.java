package com.project.online_platform.user.service;

import org.springframework.http.HttpStatus;

import com.project.online_platform.pkg.exception.ApiException;

/** The errors of the auth module, defined once so that every use case reports them identically. */
final class AuthErrors {

    private AuthErrors() {
    }

    static ApiException emailAlreadyExists() {
        return new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email is already registered");
    }

    static ApiException usernameAlreadyExists() {
        return new ApiException(HttpStatus.CONFLICT, "USERNAME_ALREADY_EXISTS", "Username is already taken");
    }

    /** One error for "unknown user" and "wrong password", so the response does not reveal which accounts exist. */
    static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                "Username/email or password is incorrect");
    }

    static ApiException accountLocked() {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Account is locked");
    }
}
