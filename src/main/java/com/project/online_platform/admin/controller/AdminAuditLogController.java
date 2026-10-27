package com.project.online_platform.admin.controller;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.admin.dto.AuditEntryResponse;
import com.project.online_platform.admin.dto.AuditFilter;
import com.project.online_platform.admin.service.AuditLogService;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;

/** UC-ADM-05 (Could) - endpoint 13 of docs/api/admin-api.md. Read-only by design. */
@RestController
@RequestMapping("/api/v1/admin/audit-log")
public class AdminAuditLogController {

    private final AuditLogService auditLog;
    private final CurrentUserProvider currentUser;

    public AdminAuditLogController(AuditLogService auditLog, CurrentUserProvider currentUser) {
        this.auditLog = auditLog;
        this.currentUser = currentUser;
    }

    /** 13. View and filter the audit log, newest first (FR-ADM-10). */
    @GetMapping
    public PagedModel<AuditEntryResponse> search(@RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String action, @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return new PagedModel<>(auditLog.search(new AuditFilter(actorId, action, targetType, targetId, from, to),
                Pages.of(page, size)));
    }
}
