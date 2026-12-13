package com.project.online_platform.admin.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.admin.dto.AuditEntryResponse;
import com.project.online_platform.admin.dto.AuditFilter;
import com.project.online_platform.admin.entity.AuditEntryEntity;
import com.project.online_platform.admin.exception.AdminErrors;
import com.project.online_platform.admin.repository.AuditEntryRepository;
import com.project.online_platform.shared.AuditEvent;

import jakarta.persistence.criteria.Predicate;

/** UC-ADM-05 Record and view audit log (FR-ADM-09, FR-ADM-10). */
@Service
public class AuditLogService {

    /**
     * The values of AuditAction (admin-api.md, section 5) and of the {@code audit_entries.action} CHECK (V4, V19).
     * Must equal {@link AuditEvent#ACTIONS}; a unit test keeps the two lists in step.
     */
    static final List<String> ACTIONS = List.of("ACCOUNT_LOCKED", "ACCOUNT_UNLOCKED", "COURSE_HIDDEN",
            "COURSE_RESTORED", "REPORT_RESOLVED", "REPORT_DISMISSED", "CATEGORY_CREATED",
            "CATEGORY_VISIBILITY_CHANGED");

    private final AuditEntryRepository repository;
    private final Clock clock;

    public AuditLogService(AuditEntryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Called by the admin services inside their own transaction, so the action and its entry commit together. */
    @Transactional
    public void record(UUID actorId, String action, String targetType, UUID targetId, String reason,
            Map<String, String> details) {
        repository.save(new AuditEntryEntity(actorId, action, targetType, targetId, blankToNull(reason), details,
                clock.instant()));
    }

    /** Entries published by other modules as {@link AuditEvent}. */
    @Transactional
    public void record(AuditEvent event) {
        repository.save(new AuditEntryEntity(event.actorId(), event.action(), event.targetType(),
                UUID.fromString(event.targetId()), blankToNull(event.reason()), event.details(), event.occurredAt()));
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public Page<AuditEntryResponse> search(AuditFilter filter, Pageable pageable) {
        if (filter.action() != null && !filter.action().isBlank()
                && !ACTIONS.contains(filter.action().trim().toUpperCase(Locale.ROOT))) {
            throw AdminErrors.invalidFilter("action", "must be one of " + String.join(", ", ACTIONS));
        }
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        return repository.findAll(toSpec(filter), newestFirst).map(AuditEntryResponse::from);
    }

    static Specification<AuditEntryEntity> toSpec(AuditFilter f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (f.action() != null && !f.action().isBlank()) {
                ps.add(cb.equal(root.get("action"), f.action().trim().toUpperCase(Locale.ROOT)));
            }
            if (f.targetId() != null) {
                ps.add(cb.equal(root.get("targetId"), f.targetId()));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
