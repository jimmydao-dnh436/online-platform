package com.project.online_platform.accessibility.repository;

import com.project.online_platform.accessibility.model.UserPreferenceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface UserPreferenceRepository extends JpaRepository<UserPreferenceEntity, UUID> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO user_preferences (user_id, font_scale, theme, high_contrast, revision, updated_at)
            VALUES (:userId, :fontScale, :theme, :highContrast, 1, CURRENT_TIMESTAMP)
            ON CONFLICT (user_id) DO UPDATE SET
                font_scale    = EXCLUDED.font_scale,
                theme         = EXCLUDED.theme,
                high_contrast = EXCLUDED.high_contrast,
                revision      = user_preferences.revision + 1,
                updated_at    = CURRENT_TIMESTAMP
            """, nativeQuery = true)
    void upsert(@Param("userId") UUID userId,
                @Param("fontScale") int fontScale,
                @Param("theme") String theme,
                @Param("highContrast") boolean highContrast);
}