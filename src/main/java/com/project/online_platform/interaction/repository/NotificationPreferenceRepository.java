package com.project.online_platform.interaction.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;

public interface NotificationPreferenceRepository extends JpaRepository<NotificationPreferenceEntity, UUID> {
}
