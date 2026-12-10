package com.project.online_platform.accessibility.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.accessibility.dto.PreferenceResponse;
import com.project.online_platform.accessibility.dto.UpdatePreferenceRequest;
import com.project.online_platform.accessibility.repository.UserPreferenceRepository;

@Service
public class PreferenceService {

    private final UserPreferenceRepository repository;

    public PreferenceService(UserPreferenceRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PreferenceResponse getPreferences(UUID userId) {
        return repository.findById(userId)
                .map(PreferenceResponse::from)
                .orElseGet(PreferenceResponse::defaults);
    }

    @Transactional
    public PreferenceResponse updatePreferences(UUID userId, UpdatePreferenceRequest request) {
        repository.upsert(
                userId,
                request.fontScale(),
                request.theme().name(),
                request.highContrast());
        return PreferenceResponse.from(repository.findById(userId).orElseThrow());
    }

    @Transactional
    public PreferenceResponse resetPreferences(UUID userId) {
        repository.upsert(
                userId,
                PreferenceResponse.DEFAULT_FONT_SCALE,
                PreferenceResponse.DEFAULT_THEME.name(),
                PreferenceResponse.DEFAULT_HIGH_CONTRAST);
        return PreferenceResponse.from(repository.findById(userId).orElseThrow());
    }
}