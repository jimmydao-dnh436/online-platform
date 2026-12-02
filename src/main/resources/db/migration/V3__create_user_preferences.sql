CREATE TABLE user_preferences (
    user_id       UUID        PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    font_scale    INTEGER     NOT NULL DEFAULT 100,
    theme         VARCHAR(10) NOT NULL DEFAULT 'LIGHT',
    high_contrast BOOLEAN     NOT NULL DEFAULT FALSE,
    revision      INTEGER     NOT NULL DEFAULT 1,
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT ck_user_preferences_font_scale CHECK (font_scale BETWEEN 80 AND 150),
    CONSTRAINT ck_user_preferences_theme      CHECK (theme IN ('LIGHT', 'DARK'))
);