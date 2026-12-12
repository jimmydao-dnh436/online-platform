package com.project.online_platform.accessibility.service;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.accessibility.dto.PreferenceResponse;
import com.project.online_platform.accessibility.dto.UpdatePreferenceRequest;
import com.project.online_platform.accessibility.model.UserPreferenceEntity;
import com.project.online_platform.accessibility.repository.UserPreferenceRepository;
import com.project.online_platform.shared.error.ApiException;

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
        if (request.expectedRevision() == null) {
            repository.upsert(userId, request.fontScale(), request.theme().name(), request.highContrast());
        } else {
            int applied = repository.upsertIfRevision(userId, request.fontScale(), request.theme().name(),
                    request.highContrast(), request.expectedRevision());
            if (applied == 0) {
                // Report the revision the client has to re-read from; 0 when nothing is stored.
                int current = repository.findById(userId).map(UserPreferenceEntity::getRevision).orElse(0);
                throw new ApiException(HttpStatus.CONFLICT, "PREFERENCES_REVISION_CONFLICT",
                        "The preferences were changed from another device; reload them and try again",
                        Map.of("currentRevision", current));
            }
        }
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