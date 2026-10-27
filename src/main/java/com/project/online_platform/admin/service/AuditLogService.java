package com.project.online_platform.admin.service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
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
import com.project.online_platform.admin.repository.AuditEntryRepository;
import com.project.online_platform.shared.AuditEvent;

import jakarta.persistence.criteria.Predicate;

/** UC-ADM-05 Record and view audit log (FR-ADM-09, FR-ADM-10). */
@Service
public class AuditLogService {

    private final AuditEntryRepository repository;
    private final Clock clock;

    public AuditLogService(AuditEntryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Called by the admin services inside their own transaction, so the action and its entry commit together. */
    @Transactional
    public void record(UUID actorId, String action, String targetType, String targetId, String reason,
            Map<String, String> details) {
        repository.save(new AuditEntryEntity(actorId, action, targetType, targetId, blankToNull(reason), details,
                clock.instant()));
    }

    /** Entries published by other modules as {@link AuditEvent}. */
    @Transactional
    public void record(AuditEvent event) {
        repository.save(new AuditEntryEntity(event.actorId(), event.action(), event.targetType(), event.targetId(),
                blankToNull(event.reason()), event.details(), event.occurredAt()));
    }

    /** Newest first. */
    @Transactional(readOnly = true)
    public Page<AuditEntryResponse> search(AuditFilter filter, Pageable pageable) {
        Pageable newestFirst = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id")));
        return repository.findAll(toSpec(filter), newestFirst).map(AuditEntryResponse::from);
    }

    static Specification<AuditEntryEntity> toSpec(AuditFilter f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (f.actorId() != null) {
                ps.add(cb.equal(root.get("actorId"), f.actorId()));
            }
            if (f.action() != null && !f.action().isBlank()) {
                ps.add(cb.equal(root.get("action"), f.action().trim().toUpperCase()));
            }
            if (f.targetType() != null && !f.targetType().isBlank()) {
                ps.add(cb.equal(root.get("targetType"), f.targetType().trim().toUpperCase()));
            }
            if (f.targetId() != null && !f.targetId().isBlank()) {
                ps.add(cb.equal(root.get("targetId"), f.targetId().trim()));
            }
            if (f.from() != null) {
                ps.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), f.from()));
            }
            if (f.to() != null) {
                ps.add(cb.lessThan(root.get("occurredAt"), f.to()));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
