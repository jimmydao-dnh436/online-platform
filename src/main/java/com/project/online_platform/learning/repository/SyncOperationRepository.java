package com.project.online_platform.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.entity.SyncOperationKey;

/** Receipts of processed offline operations, looked up by (account, operation id). */
public interface SyncOperationRepository extends JpaRepository<SyncOperationEntity, SyncOperationKey> {
}
