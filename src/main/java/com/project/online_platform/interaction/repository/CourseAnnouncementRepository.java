package com.project.online_platform.interaction.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;

public interface CourseAnnouncementRepository extends JpaRepository<CourseAnnouncementEntity, UUID> {

    Page<CourseAnnouncementEntity> findByCourseIdOrderByCreatedAtDesc(UUID courseId, Pageable pageable);
}
