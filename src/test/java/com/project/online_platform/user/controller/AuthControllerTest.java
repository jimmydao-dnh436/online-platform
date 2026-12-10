package com.project.online_platform.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import com.project.online_platform.user.dto.*;
import com.project.online_platform.user.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.method.annotation.AuthenticationPrincipalArgumentResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.pkg.exception.GlobalExceptionHandler;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.PlatformRole;

/**
 * Checks the HTTP contract (status codes and JSON shapes) of docs/api/auth-api.md.
 * Standalone MockMvc: no Spring context, no database, and no security filters; the services are mocks.
 * The security rules themselves (which paths need a token) are checked in SecurityConfigTest.
 */
@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String VALID_REGISTER_BODY = """
            {"username":"NguyenVanA","email":"learner@example.com","password":"S3curePass!","displayName":"Nguyen Van A"}
            """;

    @Mock
    private RegisterService registerService;
    @Mock
    private LoginService loginService;
    @Mock
    private RefreshService refreshService;
    @Mock
    private LogoutService logoutService;
    @Mock
    private ProfileService profileService;
    @Mock
    private ChangePasswordService changePasswordService;
    @Mock
    private PasswordResetService passwordResetService;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                        new AuthController(registerService, loginService,
                                            refreshService, logoutService,
                                            profileService, changePasswordService,
                                            passwordResetService))
                .setControllerAdvice(new GlobalExceptionHandler())
                // Standalone MockMvc does not register this resolver; it is what fills @AuthenticationPrincipal.
                .setCustomArgumentResolvers(new AuthenticationPrincipalArgumentResolver())
                .build();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registerReturns201WithTheProfileAndNoToken() throws Exception {
        UUID id = UUID.randomUUID();
        when(registerService.register(any(RegisterRequest.class))).thenReturn(new ProfileResponse(id, "NguyenVanA",
                "learner@example.com", "Nguyen Van A", PlatformRole.USER, AccountStatus.ACTIVE,
                Instant.parse("2026-09-30T08:15:00Z")));

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.username").value("NguyenVanA"))
                .andExpect(jsonPath("$.platformRole").value("USER"))
                // Register does not log the user in, and the response never carries a credential.
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerWithInvalidBodyReturns400WithFieldErrors() throws Exception {
        String body = """
                {"username":"a b","email":"learner@example.com","password":"weak","displayName":"N"}
                """;

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.username").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.email").doesNotExist());
        verifyNoInteractions(registerService);
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void registerConflictReturns409WithCode() throws Exception {
        when(registerService.register(any(RegisterRequest.class)))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_EXISTS", "Email is already registered"));

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.detail").value("Email is already registered"));
    }

    @Test
    void loginReturns200WithTokenPair() throws Exception {
        when(loginService.login(any(LoginRequest.class)))
                .thenReturn(AuthResponse.bearer("access-jwt", "refresh-token", 900));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"NguyenVanA\",\"password\":\"S3curePass!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-jwt"));
    }

    @Test
    void loginWithMissingPasswordReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"NguyenVanA\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.password").exists());
        verifyNoInteractions(loginService);
    }

    @Test
    void loginWithWrongCredentialsReturns401() throws Exception {
        when(loginService.login(any(LoginRequest.class)))
                .thenThrow(new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Username/email or password is incorrect"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"NguyenVanA\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void refreshReturns200WithANewTokenPair() throws Exception {
        when(refreshService.refresh(any(RefreshTokenRequest.class)))
                .thenReturn(AuthResponse.bearer("new-access", "new-refresh", 900));

        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"old-refresh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("new-access"))
                .andExpect(jsonPath("$.refreshToken").value("new-refresh"));
    }

    @Test
    void refreshWithABlankTokenReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.refreshToken").exists());
        verifyNoInteractions(refreshService);
    }

    @Test
    void refreshWithAnInvalidTokenReturns401WithCode() throws Exception {
        when(refreshService.refresh(any(RefreshTokenRequest.class)))
                .thenThrow(new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "Refresh token is invalid or expired"));

        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"stale\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
    }

    @Test
    void refreshOfALockedAccountReturns403() throws Exception {
        when(refreshService.refresh(any(RefreshTokenRequest.class)))
                .thenThrow(new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_LOCKED", "Account is locked"));

        mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"valid\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    @Test
    void logoutReturns204WithNoBody() throws Exception {
        mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"some-token\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(logoutService).logout(new RefreshTokenRequest("some-token"));
    }

    @Test
    void logoutWithoutATokenReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        verifyNoInteractions(logoutService);
    }

    @Test
    void meReturnsTheProfileOfTheTokenSubject() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);
        when(profileService.getProfile(userId)).thenReturn(new ProfileResponse(userId, "NguyenVanA",
                "learner@example.com", "Nguyen Van A", PlatformRole.USER, AccountStatus.ACTIVE,
                Instant.parse("2026-09-30T08:15:00Z")));

        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(userId.toString()))
                .andExpect(jsonPath("$.username").value("NguyenVanA"))
                .andExpect(jsonPath("$.platformRole").value("USER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.createdAt").value("2026-09-30T08:15:00Z"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void meOfADeletedAccountReturns404() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);
        when(profileService.getProfile(userId))
                .thenThrow(new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User no longer exists"));

        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
    }

    /** Puts a verified-looking JWT in the security context, as BearerTokenAuthenticationFilter does at runtime. */
    private static void authenticateAs(UUID userId) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(userId.toString())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    @Test
    void changePasswordReturns204NoContent() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);

        mvc.perform(put("/api/v1/auth/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"S3curePass!\",\"newPassword\":\"N3wPass!2\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(changePasswordService).changePassword(userId, new ChangePasswordRequest("S3curePass!", "N3wPass!2"));
    }

    @Test
    void changePasswordWithWeakNewPasswordReturns400() throws Exception {
        UUID userId = UUID.randomUUID();
        authenticateAs(userId);

        mvc.perform(put("/api/v1/auth/me/password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"S3curePass!\",\"newPassword\":\"weak\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.newPassword").exists());
        verifyNoInteractions(changePasswordService);
    }

    @Test
    void forgotPasswordReturns202Accepted() throws Exception {
        mvc.perform(post("/api/v1/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"learner@example.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));

        verify(passwordResetService).requestReset(new ForgotPasswordRequest("learner@example.com"));
    }

    @Test
    void resetPasswordReturns204NoContent() throws Exception {
        mvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"raw-token\",\"newPassword\":\"N3wPass!2\"}"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(passwordResetService).resetPassword(new ResetPasswordRequest("raw-token", "N3wPass!2"));
    }

    @Test
    void resetPasswordWithInvalidTokenReturns400() throws Exception {
        org.mockito.Mockito.doThrow(new ApiException(HttpStatus.BAD_REQUEST, "INVALID_RESET_TOKEN",
                        "Reset token is invalid or has expired"))
                .when(passwordResetService).resetPassword(any(ResetPasswordRequest.class));

        mvc.perform(post("/api/v1/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resetToken\":\"bad-token\",\"newPassword\":\"N3wPass!2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RESET_TOKEN"));
    }

    @Test
    void concurrentUpdateExceptionsAreMappedTo409ConcurrentUpdate() throws Exception {
        org.mockito.Mockito.doThrow(new org.springframework.dao.OptimisticLockingFailureException("stale row"))
                .when(registerService).register(any(RegisterRequest.class));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REGISTER_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }
}
