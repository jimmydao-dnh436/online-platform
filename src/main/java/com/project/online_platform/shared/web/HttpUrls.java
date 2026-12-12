package com.project.online_platform.shared.web;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Validation of URLs that a user stores and that other users' browsers later load (lesson material, course
 * thumbnails). The value is only parsed, never fetched, so nothing leaves the server.
 */
public final class HttpUrls {

    /** Same bound as the {@code @Size(max = 500)} of the request DTOs and the column length. */
    public static final int MAX_LENGTH = 500;

    private HttpUrls() {
    }

    /**
     * True only for an absolute {@code http}/{@code https} URL that has a host, no user info and a valid port, at
     * most {@value #MAX_LENGTH} characters. This rejects {@code javascript:}, {@code data:}, {@code file:}, relative
     * paths such as {@code /video.mp4} and addresses without a host such as {@code http:///x}. User info
     * ({@code https://trusted.example.com@evil.example/x}) is refused because it makes a link look as if it points
     * to another site.
     */
    public static boolean isHttpUrl(String value) {
        if (value == null || value.length() > MAX_LENGTH) {
            return false;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            boolean httpScheme = scheme != null
                    && ("http".equals(scheme.toLowerCase(Locale.ROOT)) || "https".equals(scheme.toLowerCase(Locale.ROOT)));
            // getPort() is -1 when the URL has no port. A port that does not fit an int makes the parse fall back
            // to a registry-based authority (host null), so it is refused by the host check; a port above 65535
            // parses fine and is refused here.
            boolean validPort = uri.getPort() <= 65535;
            return httpScheme && uri.getHost() != null && !uri.getHost().isBlank()
                    && uri.getUserInfo() == null && validPort;
        } catch (URISyntaxException ex) {
            // Spaces, bad escapes and similar syntax errors are simply "not a valid URL".
            return false;
        }
    }
}
