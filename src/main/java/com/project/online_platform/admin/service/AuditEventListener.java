package com.project.online_platform.admin.service;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import com.project.online_platform.shared.AuditEvent;

/**
 * Stores {@link AuditEvent}s published by other modules (e.g. the course team removing a comment).
 * Runs after the publisher's transaction commits; Spring Modulith keeps the event until this succeeds, so no
 * entry is lost and none is written for an action that was rolled back.
 */
@Component
public class AuditEventListener {

    private final AuditLogService auditLog;

    public AuditEventListener(AuditLogService auditLog) {
        this.auditLog = auditLog;
    }

    @ApplicationModuleListener
    public void on(AuditEvent event) {
        auditLog.record(event);
    }
}
