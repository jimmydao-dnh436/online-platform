package com.project.online_platform.user.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.LoginRequest;
import com.project.online_platform.user.dto.ProfileResponse;
import com.project.online_platform.user.dto.RefreshTokenRequest;
import com.project.online_platform.user.dto.RegisterRequest;
import com.project.online_platform.user.service.LoginService;
import com.project.online_platform.user.service.LogoutService;
import com.project.online_platform.user.service.ProfileService;
import com.project.online_platform.user.service.RefreshService;
import com.project.online_platform.user.service.RegisterService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * HTTP layer of the auth endpoints; the contract is docs/api/auth-api.md.
 * It only binds and validates the request and calls the use case: business rules live in the services,
 * and errors are turned into responses by {@code GlobalExceptionHandler}.
 */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth", description = "Register, log in, refresh the session, log out and read the own profile")
public class AuthController {

    private final RegisterService registerService;
    private final LoginService loginService;
    private final RefreshService refreshService;
    private final LogoutService logoutService;
    private final ProfileService profileService;

    public AuthController(RegisterService registerService, LoginService loginService,
            RefreshService refreshService, LogoutService logoutService, ProfileService profileService) {
        this.registerService = registerService;
        this.loginService = loginService;
        this.refreshService = refreshService;
        this.logoutService = logoutService;
        this.profileService = profileService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create an account",
            description = "Does not log the user in: call /login afterwards to get a token pair.")
    public ProfileResponse register(@Valid @RequestBody RegisterRequest request) {
        return registerService.register(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Log in with a username or an email")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return loginService.login(request);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange a refresh token for a new token pair",
            description = "The presented refresh token is revoked. Presenting a revoked token revokes all sessions of the user.")
    public AuthResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return refreshService.refresh(request);
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Revoke a refresh token (log out of this device)",
            description = "Always 204, even when the token is unknown or already revoked.")
    public void logout(@Valid @RequestBody RefreshTokenRequest request) {
        logoutService.logout(request);
    }

    /**
     * The caller is identified by the {@code sub} claim of the access token, which Spring Security has already
     * verified (signature, expiry, issuer) before this method runs. The id comes from the token, never from
     * the URL, so a user cannot ask for somebody else's profile through this endpoint.
     */
    @GetMapping("/me")
    @Operation(summary = "Profile of the logged-in user", security = @SecurityRequirement(name = "bearerAuth"))
    public ProfileResponse me(@AuthenticationPrincipal Jwt jwt) {
        return profileService.getProfile(UUID.fromString(jwt.getSubject()));
    }
}
