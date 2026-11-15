package com.project.online_platform.user.dto;

/**
 * Validation rules shared by the auth DTOs. Kept in one place so the register endpoint and the planned
 * password endpoints enforce exactly the same limits. The rules are documented in docs/api/auth-api.md.
 */
public final class AuthValidation {

    private AuthValidation() {
    }

    public static final String USERNAME_REGEX = "[A-Za-z0-9_.-]{3,30}";
    public static final String USERNAME_MESSAGE =
            "Must be 3-30 characters: letters, digits, '_', '.' or '-'";

    /**
     * At least one uppercase letter, one digit and one ASCII punctuation character, 8-72 printable ASCII
     * characters. The pattern is matched against the whole value, so no anchors are needed.
     * <p>
     * ASCII only, on purpose: BCrypt reads at most 72 <em>bytes</em>, and one ASCII character is one byte,
     * so the character limit is also the byte limit. With non-ASCII input a 72-character password could
     * silently lose its tail.
     */
    public static final String PASSWORD_REGEX = "(?=.*[A-Z])(?=.*\\d)(?=.*\\p{Punct})[ -~]{8,72}";
    public static final String PASSWORD_MESSAGE =
            "Must be 8-72 ASCII characters with an uppercase letter, a digit and a special character";

    public static final int EMAIL_MAX_LENGTH = 255;
    public static final int DISPLAY_NAME_MAX_LENGTH = 100;

    /** Number of password bytes BCrypt takes into account. */
    public static final int BCRYPT_MAX_PASSWORD_BYTES = 72;
}
