package com.project.online_platform.user.service;

import static com.project.online_platform.user.dto.AuthValidation.fitsBcryptLimit;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.LoginRequest;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Use case: verify a username-or-email and password, then issue a new token pair.
 * The lookup and the password check are done by Spring Security's {@code AuthenticationManager}
 * (see {@code AuthUserDetailsService}); this class only translates the outcome into our API errors.
 */
@Service
public class LoginService {

    private final AuthenticationManager authenticationManager;
    private final TokenIssuer tokenIssuer;

    private final UserRepository users;

    public LoginService(AuthenticationManager authenticationManager, TokenIssuer tokenIssuer, UserRepository users) {
        this.authenticationManager = authenticationManager;
        this.tokenIssuer = tokenIssuer;
        this.users = users;
    }

    /**
     * Each successful login creates its own refresh token, so every device or session can be revoked alone.
     * <p>
     * Spring already hides whether the identifier exists: an unknown identifier and a wrong password both
     * end as {@code BadCredentialsException}, and an unknown identifier still costs one BCrypt comparison.
     *
     * @throws com.project.online_platform.shared.error.ApiException {@code 401} for an unknown identifier
     *         or a wrong password, {@code 403} when the password is right but the account is locked
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        // ERROR 401 INVALID_CREDENTIALS: password longer than BCrypt's 72 bytes, so it cannot be correct.
        if (!fitsBcryptLimit(request.password())) {
            SecurityEvents.record(SecurityEvents.Type.LOGIN_FAILED, null);
            throw AuthErrors.invalidCredentials();
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.identifier(), request.password()));
        } catch (BadCredentialsException e) {
            // ERROR 401 INVALID_CREDENTIALS: unknown identifier OR wrong password. Spring reports both as
            // BadCredentialsException (it turns UsernameNotFoundException into it), so they look the same.
            // The id is looked up for the log only, and for every failure, known identifier or not.
            SecurityEvents.record(SecurityEvents.Type.LOGIN_FAILED, AuthUserDetailsService
                    .findByIdentifier(users, request.identifier()).map(UserEntity::getId).orElse(null));
            throw AuthErrors.invalidCredentials();
        }

        AuthUserDetails user = (AuthUserDetails) authentication.getPrincipal();
        // The account may have changed while the password was being checked, so it is locked and read again: the
        // session must not be issued on a password or a status that has been replaced since (FR-ACC-03).
        UserRepository.SessionRow current = users.lockById(user.id())
                .flatMap(users::findSessionRowById)
                // ERROR 401 INVALID_CREDENTIALS: the account was deleted in the meantime.
                .orElseThrow(AuthErrors::invalidCredentials);
        // ERROR 403 ACCOUNT_LOCKED: reached only when the password was correct.
        // Checked after the password on purpose, so only someone who knows the correct password
        // learns that an account is locked.
        if (current.getStatus() == AccountStatus.LOCKED) {
            SecurityEvents.record(SecurityEvents.Type.LOGIN_FAILED, user.id());
            throw AuthErrors.accountLocked();
        }
        // ERROR 401 INVALID_CREDENTIALS: the password was changed or reset after it was checked.
        if (current.getAuthVersion() != user.authVersion()) {
            SecurityEvents.record(SecurityEvents.Type.LOGIN_FAILED, user.id());
            throw AuthErrors.invalidCredentials();
        }
        return tokenIssuer.issueFor(user.id(), user.email(), user.role(), user.authVersion());
    }
}
