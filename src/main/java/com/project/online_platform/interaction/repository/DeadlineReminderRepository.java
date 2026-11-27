package com.project.online_platform.interaction.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.interaction.entity.DeadlineReminderEntity;

public interface DeadlineReminderRepository extends JpaRepository<DeadlineReminderEntity, UUID> {

    List<DeadlineReminderEntity> findByRemindedAtIsNullAndDueAtBetweenOrderByDueAtAsc(Instant from, Instant to);
}
