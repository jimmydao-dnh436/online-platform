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

    /**
     * Same write as {@link #upsert} but applied only when the stored revision equals {@code expectedRevision}
     * (0 means "no row yet"), all in one statement so two devices cannot both pass the check.
     * <ul>
     *   <li>No row: the INSERT runs only when {@code expectedRevision} is 0 (the SELECT returns no row otherwise).</li>
     *   <li>Row exists: ON CONFLICT is reached only when the SELECT returns a row, which is why it also lets a row
     *       through when the stored revision already equals the expected one. The UPDATE then runs only when its
     *       WHERE matches; PostgreSQL re-evaluates that WHERE on the latest committed row after waiting for a
     *       concurrent writer, so two devices cannot both win. Otherwise nothing changes.</li>
     * </ul>
     *
     * @return 1 when the write was applied, 0 when the revision did not match
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            INSERT INTO user_preferences (user_id, font_scale, theme, high_contrast, revision, updated_at)
            SELECT :userId, :fontScale, :theme, :highContrast, 1, CURRENT_TIMESTAMP
             WHERE :expectedRevision = 0
                OR EXISTS (SELECT 1 FROM user_preferences p
                            WHERE p.user_id = :userId AND p.revision = :expectedRevision)
            ON CONFLICT (user_id) DO UPDATE SET
                font_scale    = EXCLUDED.font_scale,
                theme         = EXCLUDED.theme,
                high_contrast = EXCLUDED.high_contrast,
                revision      = user_preferences.revision + 1,
                updated_at    = CURRENT_TIMESTAMP
             WHERE user_preferences.revision = :expectedRevision
            """, nativeQuery = true)
    int upsertIfRevision(@Param("userId") UUID userId,
                         @Param("fontScale") int fontScale,
                         @Param("theme") String theme,
                         @Param("highContrast") boolean highContrast,
                         @Param("expectedRevision") int expectedRevision);
}
