package com.project.online_platform.accessibility.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.accessibility.dto.PreferenceResponse;
import com.project.online_platform.accessibility.dto.UpdatePreferenceRequest;
import com.project.online_platform.accessibility.model.ThemeMode;
import com.project.online_platform.accessibility.model.UserPreferenceEntity;
import com.project.online_platform.accessibility.repository.UserPreferenceRepository;

@Service
public class PreferenceService {

    private final UserPreferenceRepository repository;

    public PreferenceService(UserPreferenceRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public PreferenceResponse getPreferences(UUID userId) {
        UserPreferenceEntity entity = repository.findById(userId)
                .orElseGet(() -> createDefault(userId));
        return PreferenceResponse.from(entity);
    }

    @Transactional
    public PreferenceResponse updatePreferences(UUID userId, UpdatePreferenceRequest request) {
        UserPreferenceEntity entity = repository.findById(userId)
                .orElseGet(() -> createDefault(userId));
        entity.setFontScale(request.fontScale());
        entity.setTheme(request.theme());
        entity.setHighContrast(request.highContrast());
        entity.setRevision(entity.getRevision() + 1);
        return PreferenceResponse.from(repository.save(entity));
    }

    @Transactional
    public PreferenceResponse resetPreferences(UUID userId) {
        UserPreferenceEntity entity = repository.findById(userId)
                .orElseGet(() -> createDefault(userId));
        entity.setFontScale(100);
        entity.setTheme(ThemeMode.LIGHT);
        entity.setHighContrast(false);
        entity.setRevision(entity.getRevision() + 1);
        return PreferenceResponse.from(repository.save(entity));
    }

    private UserPreferenceEntity createDefault(UUID userId) {
        UserPreferenceEntity entity = new UserPreferenceEntity();
        entity.setUserId(userId);
        return repository.save(entity);
    }
}