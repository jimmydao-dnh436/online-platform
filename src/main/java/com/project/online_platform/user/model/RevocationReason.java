package com.project.online_platform.user.model;

/** Why a refresh token stopped being usable; stored in {@code refresh_tokens.revoked_reason}. */
public enum RevocationReason {
    /** Exchanged for a new pair. Seeing this token again means somebody else holds a copy of it. */
    ROTATED,
    LOGOUT,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    ACCOUNT_LOCKED,
    /** Ended together with every other session because a rotated token came back. */
    REUSE_DETECTED
}
