package com.project.online_platform.user.dto;

/**
 * Token pair returned by register, login and (later) refresh.
 *
 * @param accessToken  signed JWT, sent as {@code Authorization: Bearer <accessToken>}
 * @param refreshToken opaque random string, exchanged at {@code /refresh}
 * @param tokenType    always {@code Bearer}
 * @param expiresIn    lifetime of the access token in seconds
 */
public record AuthResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {

    private static final String BEARER = "Bearer";

    public static AuthResponse bearer(String accessToken, String refreshToken, long expiresIn) {
        return new AuthResponse(accessToken, refreshToken, BEARER, expiresIn);
    }

    /** Leaves the tokens out so that logging a response can never leak a credential. */
    @Override
    public String toString() {
        return "AuthResponse[tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";
    }
}
