package com.project.online_platform.user.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.user.dto.AuthResponse;
import com.project.online_platform.user.dto.LoginRequest;
import com.project.online_platform.user.dto.RegisterRequest;
import com.project.online_platform.user.service.LoginService;
import com.project.online_platform.user.service.RegisterService;

import jakarta.validation.Valid;

/**
 * HTTP layer of the auth endpoints; the contract is docs/api/auth-api.md.
 * It only binds and validates the request and calls the use case: business rules live in the services,
 * and errors are turned into responses by {@code GlobalExceptionHandler}.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final RegisterService registerService;
    private final LoginService loginService;

    public AuthController(RegisterService registerService, LoginService loginService) {
        this.registerService = registerService;
        this.loginService = loginService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        return registerService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return loginService.login(request);
    }
}
