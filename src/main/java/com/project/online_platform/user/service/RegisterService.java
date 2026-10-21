package com.project.online_platform.user.service;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.RegisterRequest;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/** Use case: create an account and log the new user in. */
@Service
public class RegisterService {

    // Names of the unique indexes in V1__create_user_tables.sql, used to tell which rule a race violated.
    private static final String EMAIL_INDEX = "uq_users_email";
    private static final String USERNAME_INDEX = "uq_users_username";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;

    public RegisterService(UserRepository users, PasswordEncoder passwordEncoder, TokenIssuer tokenIssuer) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenIssuer = tokenIssuer;
    }

    /**
     * Creates the account and its first refresh token in one transaction: if anything fails,
     * no user row is left behind without tokens.
     *
     * @throws com.project.online_platform.pkg.exception.ApiException {@code 409} when the email or
     *         username is already in use
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // Cheap checks first, so the common duplicate case fails before any password hashing.
        // ERROR 409 EMAIL_ALREADY_EXISTS
        if (users.existsByEmail(request.email())) {
            throw AuthErrors.emailAlreadyExists();
        }
        // ERROR 409 USERNAME_ALREADY_EXISTS
        if (users.existsByUsernameCaseInsensitive(request.username())) {
            throw AuthErrors.usernameAlreadyExists();
        }

        UserEntity user = new UserEntity();
        user.setUsername(request.username());
        user.setEmail(request.email());
        user.setDisplayName(request.displayName());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        // platformRole and status keep their defaults (USER, ACTIVE): the client cannot choose them.

        try {
            // Flush now, not at commit, so a violation surfaces here where it can be translated.
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // ERROR 409 EMAIL_ALREADY_EXISTS / USERNAME_ALREADY_EXISTS (lost a race, see toDomainError);
            // any other violation is rethrown as is and ends as 500.
            throw toDomainError(e);
        }
        return tokenIssuer.issueFor(user.getId(), user.getEmail());
    }

    /**
     * Two simultaneous requests can both pass the existence checks above; the unique indexes are the real
     * guarantee, and the loser of the race arrives here. Unknown violations are rethrown unchanged.
     */
    private static RuntimeException toDomainError(DataIntegrityViolationException e) {
        if (e.getCause() instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
            String constraint = violation.getConstraintName();
            if (constraint.contains(EMAIL_INDEX)) {
                return AuthErrors.emailAlreadyExists();      // 409 EMAIL_ALREADY_EXISTS
            }
            if (constraint.contains(USERNAME_INDEX)) {
                return AuthErrors.usernameAlreadyExists();   // 409 USERNAME_ALREADY_EXISTS
            }
        }
        return e;                                            // unknown violation: not an ApiException, so 500
    }
}
