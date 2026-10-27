package com.project.online_platform.admin.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.admin.dto.ResolveReportRequest;
import com.project.online_platform.admin.service.ReportModerationService;
import com.project.online_platform.shared.contract.ContentReportView;
import com.project.online_platform.shared.security.CurrentUserProvider;
import com.project.online_platform.shared.web.Pages;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/** UC-ADM-03 - endpoints 6 to 8 of docs/api/admin-api.md. */
@RestController
@RequestMapping("/api/v1/admin/reports")
public class AdminContentReportController {

    private final ReportModerationService service;
    private final CurrentUserProvider currentUser;

    public AdminContentReportController(ReportModerationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** 6. Reports by status, OPEN by default (FR-ADM-05). */
    @GetMapping
    public PagedModel<ContentReportView> list(@RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return new PagedModel<>(service.list(status, Pages.of(page, size)));
    }

    /** 7. One report. */
    @GetMapping("/{reportId}")
    public ContentReportView get(@PathVariable UUID reportId, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.get(reportId);
    }

    /** 8. Resolve: remove the content or dismiss the report (BR-INT-02). */
    @PostMapping("/{reportId}/resolution")
    public ContentReportView resolve(@PathVariable UUID reportId, @Valid @RequestBody ResolveReportRequest body,
            HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return service.resolve(currentUser.requireUserId(request), reportId, body.decision(), body.note());
    }
}
