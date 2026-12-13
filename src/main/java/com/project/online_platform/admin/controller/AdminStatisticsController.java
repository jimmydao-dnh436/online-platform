package com.project.online_platform.admin.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.admin.dto.DashboardResponse;
import com.project.online_platform.admin.service.AdminStatisticsService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;

/** UC-ADM-04 (Could) - endpoint 8 of docs/api/admin-api.md. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminStatisticsController {

    private final AdminStatisticsService service;
    private final CurrentUserProvider currentUser;

    public AdminStatisticsController(AdminStatisticsService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 8. Dashboard (FR-ADM-07). No parameter. */
    @GetMapping("/dashboard")
    public DashboardResponse dashboard(HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.dashboard();
    }
}
