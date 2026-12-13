package com.project.online_platform.accessibility.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.project.online_platform.accessibility.dto.PreferenceResponse;
import com.project.online_platform.accessibility.dto.UpdatePreferenceRequest;
import com.project.online_platform.accessibility.model.ThemeMode;
import com.project.online_platform.accessibility.model.UserPreferenceEntity;
import com.project.online_platform.accessibility.repository.UserPreferenceRepository;

@ExtendWith(MockitoExtension.class)
class PreferenceServiceTest {

    @Mock
    private UserPreferenceRepository repository;

    @InjectMocks
    private PreferenceService service;

    private UUID userId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
    }

    @Test
    void getPreferencesReturnsDefaultsWithoutInsertingWhenNotFound() {
        when(repository.findById(userId)).thenReturn(Optional.empty());

        PreferenceResponse response = service.getPreferences(userId);

        assertThat(response.fontScale()).isEqualTo(100);
        assertThat(response.theme()).isEqualTo(ThemeMode.LIGHT);
        assertThat(response.highContrast()).isFalse();
        assertThat(response.revision()).isEqualTo(0);
        assertThat(response.updatedAt()).isNull();
        verify(repository, never()).save(any());
    }

    @Test
    void getPreferencesReturnsExistingSettings() {
        UserPreferenceEntity existing = entity(120, ThemeMode.DARK, true, 4);
        when(repository.findById(userId)).thenReturn(Optional.of(existing));

        PreferenceResponse response = service.getPreferences(userId);

        assertThat(response.fontScale()).isEqualTo(120);
        assertThat(response.theme()).isEqualTo(ThemeMode.DARK);
        assertThat(response.highContrast()).isTrue();
        assertThat(response.revision()).isEqualTo(4);
        verify(repository, never()).save(any());
    }

    @Test
    void updatePreferencesUpsertsAndReturnsPersistedEntity() {
        UserPreferenceEntity updated = entity(135, ThemeMode.DARK, true, 3);
        when(repository.findById(userId)).thenReturn(Optional.of(updated));

        PreferenceResponse response = service.updatePreferences(
                userId, new UpdatePreferenceRequest(135, ThemeMode.DARK, true));

        verify(repository).upsert(userId, 135, "DARK", true);
        assertThat(response.fontScale()).isEqualTo(135);
        assertThat(response.theme()).isEqualTo(ThemeMode.DARK);
        assertThat(response.highContrast()).isTrue();
        assertThat(response.revision()).isEqualTo(3);
    }

    @Test
    void aMatchingExpectedRevisionAppliesTheConditionalWriteOnly() {
        when(repository.upsertIfRevision(userId, 135, "DARK", true, 2)).thenReturn(1);
        when(repository.findById(userId)).thenReturn(Optional.of(entity(135, ThemeMode.DARK, true, 3)));

        PreferenceResponse response = service.updatePreferences(
                userId, new UpdatePreferenceRequest(135, ThemeMode.DARK, true, 2));

        assertThat(response.revision()).isEqualTo(3);
        verify(repository, never()).upsert(any(), org.mockito.ArgumentMatchers.anyInt(), any(),
                org.mockito.ArgumentMatchers.anyBoolean());
    }

    @Test
    void aStaleExpectedRevisionIsRefusedWithTheCurrentRevision() {
        when(repository.upsertIfRevision(userId, 135, "DARK", true, 1)).thenReturn(0);
        when(repository.findById(userId)).thenReturn(Optional.of(entity(110, ThemeMode.DARK, true, 2)));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.updatePreferences(
                userId, new UpdatePreferenceRequest(135, ThemeMode.DARK, true, 1)))
                .isInstanceOfSatisfying(com.project.online_platform.shared.error.ApiException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("PREFERENCES_REVISION_CONFLICT");
                    assertThat(e.getStatus().value()).isEqualTo(409);
                    assertThat(e.getProperties()).containsEntry("currentRevision", 2);
                });
    }

    @Test
    void resetPreferencesUpsertsDefaultsAndReturnsPersistedEntity() {
        UserPreferenceEntity resetEntity = entity(100, ThemeMode.LIGHT, false, 6);
        when(repository.findById(userId)).thenReturn(Optional.of(resetEntity));

        PreferenceResponse response = service.resetPreferences(userId);

        verify(repository).upsert(userId, 100, "LIGHT", false);
        assertThat(response.fontScale()).isEqualTo(100);
        assertThat(response.theme()).isEqualTo(ThemeMode.LIGHT);
        assertThat(response.highContrast()).isFalse();
        assertThat(response.revision()).isEqualTo(6);
    }

    private UserPreferenceEntity entity(int fontScale, ThemeMode theme, boolean highContrast, int revision) {
        UserPreferenceEntity entity = new UserPreferenceEntity();
        entity.setUserId(userId);
        entity.setFontScale(fontScale);
        entity.setTheme(theme);
        entity.setHighContrast(highContrast);
        entity.setRevision(revision);
        entity.setUpdatedAt(Instant.parse("2026-12-02T15:00:00Z"));
        return entity;
    }
}