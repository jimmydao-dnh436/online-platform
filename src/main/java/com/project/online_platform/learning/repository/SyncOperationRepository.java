package com.project.online_platform.learning.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.learning.entity.SyncOperationEntity;

public interface SyncOperationRepository extends JpaRepository<SyncOperationEntity, UUID> {
}
