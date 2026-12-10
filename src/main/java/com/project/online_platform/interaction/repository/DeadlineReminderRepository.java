package com.project.online_platform.interaction.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.interaction.entity.DeadlineReminderEntity;

/** CRUD of reminders. The hourly job does not use it: it claims rows through {@link DeadlineReminderClaims}. */
public interface DeadlineReminderRepository extends JpaRepository<DeadlineReminderEntity, UUID> {
}
