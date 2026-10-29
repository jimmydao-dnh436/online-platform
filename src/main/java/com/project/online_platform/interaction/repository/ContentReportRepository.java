package com.project.online_platform.interaction.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.ReportStatus;

public interface ContentReportRepository extends JpaRepository<ContentReportEntity, UUID> {

    Page<ContentReportEntity> findByStatusOrderByCreatedAtAsc(ReportStatus status, Pageable pageable);

    boolean existsByCommentIdAndReporterIdAndStatus(UUID commentId, UUID reporterId, ReportStatus status);
}
