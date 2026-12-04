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
    void getPreferencesCreatesAndReturnsDefaultWhenNotFound() {
        when(repository.findById(userId)).thenReturn(Optional.empty());
        when(repository.save(any(UserPreferenceEntity.class))).thenAnswer(inv -> {
            UserPreferenceEntity saved = inv.getArgument(0);
            saved.setUpdatedAt(Instant.parse("2026-12-02T15:00:00Z"));
            return saved;
        });

        PreferenceResponse response = service.getPreferences(userId);

        assertThat(response.fontScale()).isEqualTo(100);
        assertThat(response.theme()).isEqualTo(ThemeMode.LIGHT);
        assertThat(response.highContrast()).isFalse();
        assertThat(response.revision()).isEqualTo(1);
        verify(repository).save(any(UserPreferenceEntity.class));
    }

    @Test
    void getPreferencesReturnsExistingSettingsWithoutSavingAgain() {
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
    void updatePreferencesUpdatesValuesAndIncrementsRevision() {
        UserPreferenceEntity existing = entity(100, ThemeMode.LIGHT, false, 2);
        when(repository.findById(userId)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        PreferenceResponse response = service.updatePreferences(
                userId, new UpdatePreferenceRequest(135, ThemeMode.DARK, true));

        assertThat(response.fontScale()).isEqualTo(135);
        assertThat(response.theme()).isEqualTo(ThemeMode.DARK);
        assertThat(response.highContrast()).isTrue();
        assertThat(response.revision()).isEqualTo(3);
        verify(repository).save(existing);
    }

    @Test
    void resetPreferencesRestoresDefaultsAndIncrementsRevision() {
        UserPreferenceEntity existing = entity(140, ThemeMode.DARK, true, 5);
        when(repository.findById(userId)).thenReturn(Optional.of(existing));
        when(repository.save(existing)).thenReturn(existing);

        PreferenceResponse response = service.resetPreferences(userId);

        assertThat(response.fontScale()).isEqualTo(100);
        assertThat(response.theme()).isEqualTo(ThemeMode.LIGHT);
        assertThat(response.highContrast()).isFalse();
        assertThat(response.revision()).isEqualTo(6);
        verify(repository).save(existing);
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