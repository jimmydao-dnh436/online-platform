package com.project.online_platform.admin.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.project.online_platform.admin.entity.AuditEntryEntity;

public interface AuditEntryRepository extends JpaRepository<AuditEntryEntity, UUID>,
        JpaSpecificationExecutor<AuditEntryEntity> {
}
