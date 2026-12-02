package com.project.online_platform.accessibility.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.accessibility.model.UserPreferenceEntity;

public interface UserPreferenceRepository extends JpaRepository<UserPreferenceEntity, UUID> {
}