package com.project.online_platform.admin.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;

import com.project.online_platform.admin.entity.AuditEntryEntity;
import com.project.online_platform.admin.repository.AuditEntryRepository;

/** An audit log kept in a list, and an ObjectProvider that may or may not hold a bean. */
final class AdminTestSupport {

    static final Instant NOW = Instant.parse("2026-10-18T10:00:00Z");
    static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    final List<AuditEntryEntity> auditRows = new ArrayList<>();
    final List<Object> events = new ArrayList<>();
    final AuditLogService auditLog;

    AdminTestSupport() {
        AuditEntryRepository repo = mock(AuditEntryRepository.class);
        when(repo.save(any())).thenAnswer(inv -> {
            auditRows.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
        auditLog = new AuditLogService(repo, CLOCK);
    }

    AuditEntryEntity lastAudit() {
        return auditRows.get(auditRows.size() - 1);
    }

    @SuppressWarnings("unchecked")
    static <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(bean);
        return p;
    }
}
