package com.project.online_platform.user.service;

import static com.project.online_platform.user.dto.AuthValidation.BCRYPT_MAX_PASSWORD_BYTES;

import java.nio.charset.StandardCharsets;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.LoginRequest;

/**
 * Use case: verify a username-or-email and password, then issue a new token pair.
 * The lookup and the password check are done by Spring Security's {@code AuthenticationManager}
 * (see {@code AuthUserDetailsService}); this class only translates the outcome into our API errors.
 */
@Service
public class LoginService {

    private final AuthenticationManager authenticationManager;
    private final TokenIssuer tokenIssuer;

    public LoginService(AuthenticationManager authenticationManager, TokenIssuer tokenIssuer) {
        this.authenticationManager = authenticationManager;
        this.tokenIssuer = tokenIssuer;
    }

    /**
     * Each successful login creates its own refresh token, so every device or session can be revoked alone.
     * <p>
     * Spring already hides whether the identifier exists: an unknown identifier and a wrong password both
     * end as {@code BadCredentialsException}, and an unknown identifier still costs one BCrypt comparison.
     *
     * @throws com.project.online_platform.pkg.exception.ApiException {@code 401} for an unknown identifier
     *         or a wrong password, {@code 403} when the password is right but the account is locked
     */
    @Transactional
    public AuthResponse login(LoginRequest request) {
        // ERROR 401 INVALID_CREDENTIALS: password longer than BCrypt's 72 bytes, so it cannot be correct.
        if (!fitsBcryptLimit(request.password())) {
            throw AuthErrors.invalidCredentials();
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.identifier(), request.password()));
        } catch (BadCredentialsException e) {
            // ERROR 401 INVALID_CREDENTIALS: unknown identifier OR wrong password. Spring reports both as
            // BadCredentialsException (it turns UsernameNotFoundException into it), so they look the same.
            throw AuthErrors.invalidCredentials();
        }

        AuthUserDetails user = (AuthUserDetails) authentication.getPrincipal();
        // ERROR 403 ACCOUNT_LOCKED: reached only when the password was correct.
        // Checked after the password on purpose, so only someone who knows the correct password
        // learns that an account is locked.
        if (user.locked()) {
            throw AuthErrors.accountLocked();
        }
        return tokenIssuer.issueFor(user.id(), user.email(), user.role());
    }

    /**
     * BCrypt only reads the first 72 bytes and register never accepts a longer password, so a longer one
     * cannot be correct. Rejecting it early also avoids hashing arbitrarily long input.
     */
    private static boolean fitsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_PASSWORD_BYTES;
    }
}
