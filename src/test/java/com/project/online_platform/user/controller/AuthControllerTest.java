package com.project.online_platform.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.project.online_platform.pkg.exception.ApiException;
import com.project.online_platform.pkg.exception.GlobalExceptionHandler;
import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.LoginRequest;
import com.project.online_platform.user.dto.RegisterRequest;
import com.project.online_platform.user.service.LoginService;
import com.project.online_platform.user.service.RegisterService;

/**
 * Checks the HTTP contract (status codes and JSON shapes) of docs/api/auth-api.md.
 * Standalone MockMvc: no Spring context, no database, and no security filters; the services are mocks.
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

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(registerService, loginService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void registerReturns201WithTokenPair() throws Exception {
        when(registerService.register(any(RegisterRequest.class)))
                .thenReturn(AuthResponse.bearer("access-jwt", "refresh-token", 900));

        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(VALID_REGISTER_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("access-jwt"))
                .andExpect(jsonPath("$.refreshToken").value("refresh-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900));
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
}
