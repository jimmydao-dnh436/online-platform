package com.project.online_platform.shared.security;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.BufferedReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/**
 * A request whose body was read once by the rate limiter and can be read again by the controller. A servlet body
 * is a one-shot stream, so a filter that looks inside it must hand the next filter a copy (Go: read
 * {@code r.Body} into bytes, then set {@code r.Body = io.NopCloser(bytes.NewReader(b))}).
 * <p>
 * {@link #identity} picks the account the attempt is about: {@code identifier} of the login body, otherwise
 * {@code email}, otherwise {@code username}. It is trimmed and lower-cased so that "Ada@X.com " and "ada@x.com"
 * share one bucket. Only that string is kept; the password field is never read into a variable.
 */
final class AuthBody extends HttpServletRequestWrapper {

    /** Auth bodies are tiny; anything larger is not parsed (and is not buffered), so memory use stays bounded. */
    static final int MAX_BYTES = 8 * 1024;
    private static final int MAX_IDENTITY = 254;
    private static final ObjectMapper JSON = new ObjectMapper();

    private final byte[] body;

    private AuthBody(HttpServletRequest request, byte[] body) {
        super(request);
        this.body = body;
    }

    /** Buffers the body when its declared length is known and small; empty when it cannot be buffered safely. */
    static Optional<AuthBody> buffer(HttpServletRequest request) throws IOException {
        int length = request.getContentLength();
        if (length <= 0 || length > MAX_BYTES) {
            return Optional.empty();
        }
        return Optional.of(new AuthBody(request, request.getInputStream().readNBytes(length)));
    }

    /** The normalised account identity of the body, or empty for a missing, malformed or non-JSON body. */
    Optional<String> identity() {
        try {
            JsonNode root = JSON.readTree(body);
            for (String field : new String[] { "identifier", "email", "username" }) {
                JsonNode value = root == null ? null : root.get(field);
                if (value != null && value.isTextual() && !value.asText().isBlank()) {
                    String text = value.asText().trim().toLowerCase(Locale.ROOT);
                    return Optional.of(text.length() > MAX_IDENTITY ? text.substring(0, MAX_IDENTITY) : text);
                }
            }
        } catch (IOException | RuntimeException ex) {
            // Not JSON: the controller will answer 400; the limiter just has no identity for it.
        }
        return Optional.empty();
    }

    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream in = new ByteArrayInputStream(body);
        return new ServletInputStream() {
            @Override
            public int read() {
                return in.read();
            }

            @Override
            public boolean isFinished() {
                return in.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener listener) {
                throw new UnsupportedOperationException("Synchronous reads only");
            }
        };
    }

    @Override
    public BufferedReader getReader() {
        Charset charset = getCharacterEncoding() == null ? StandardCharsets.UTF_8 : Charset.forName(getCharacterEncoding());
        return new BufferedReader(new InputStreamReader(getInputStream(), charset));
    }
}
