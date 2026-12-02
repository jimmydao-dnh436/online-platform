package com.project.online_platform.accessibility.model;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_preferences")
@Getter
@Setter
@NoArgsConstructor
public class UserPreferenceEntity {

    @Id
    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "font_scale", nullable = false)
    private int fontScale = 100;

    @Enumerated(EnumType.STRING)
    @Column(name = "theme", nullable = false)
    private ThemeMode theme = ThemeMode.LIGHT;

    @Column(name = "high_contrast", nullable = false)
    private boolean highContrast = false;

    @Column(name = "revision", nullable = false)
    private int revision = 1;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}