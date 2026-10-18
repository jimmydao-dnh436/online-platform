package com.project.online_platform.admin.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.admin.dto.ChangeAccountStatusRequest;
import com.project.online_platform.admin.dto.ChangeAccountStatusRequest.AccountStatus;
import com.project.online_platform.admin.service.UserAdministrationService;
import com.project.online_platform.shared.contract.UserAccountView;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-ADM-01 - endpoints 1 to 3 of docs/api/admin-api.md. */
@RestController
@RequestMapping("/api/v1/admin/users")
public class AdminUserController {

    private final UserAdministrationService service;
    private final CurrentUserProvider currentUser;

    public AdminUserController(UserAdministrationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 1. List and search users (FR-ADM-01). */
    @GetMapping
    public PagedModel<UserAccountView> search(@RequestParam(required = false) String q,
            @RequestParam(required = false) AccountStatus status, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return new PagedModel<>(service.search(q, status, Pages.of(page, size)));
    }

    /** 2. One user. */
    @GetMapping("/{userId}")
    public UserAccountView get(@PathVariable UUID userId, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.get(userId);
    }

    /** 3. Lock or unlock (FR-ADM-02). */
    @PatchMapping("/{userId}/status")
    public UserAccountView changeStatus(@PathVariable UUID userId, @Valid @RequestBody ChangeAccountStatusRequest body,
            HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.changeStatus(currentUser.requireUserId(request), userId, body.status(), body.reason());
    }
}
