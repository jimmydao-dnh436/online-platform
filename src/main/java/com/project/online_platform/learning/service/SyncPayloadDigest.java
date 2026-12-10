package com.project.online_platform.learning.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;

/**
 * Fingerprint of one validated sync operation, stored in the receipt so that a resend of the same request can be told
 * apart from a different request that reuses the operation id (OFF-01).
 * <p>
 * The digest is the lowercase hex SHA-256 (UTF-8) of the text
 * {@code type|courseId|lessonId|recordedAt|positionSeconds|positionPercent}:
 * <ul>
 * <li>{@code type} is the enum name; the ids are canonical lowercase UUID text;</li>
 * <li>{@code recordedAt} is {@link java.time.Instant#toString()}, so the same instant always prints the same
 * whatever precision or offset the client wrote it with;</li>
 * <li>a field that is absent or irrelevant to the type is the empty string. For COMPLETE_LESSON both position
 * fields are irrelevant (the server ignores them), so they stay empty even when the client sends them; for
 * SAVE_POSITION they are relevant.</li>
 * </ul>
 * It is computed from parsed fields, never from the raw JSON, so key order and whitespace cannot change it. Only call
 * it for an operation that passed validation. It is a pure function: Go equivalent, a plain
 * {@code func digest(op, type) string} around {@code sha256.Sum256}.
 */
final class SyncPayloadDigest {

    private static final char SEPARATOR = '|';

    private SyncPayloadDigest() {
    }

    static String digest(SyncOperation op, SyncOperationType type) {
        boolean hasPosition = type == SyncOperationType.SAVE_POSITION;
        String canonical = type.name()
                + SEPARATOR + op.courseId()
                + SEPARATOR + op.lessonId()
                + SEPARATOR + op.recordedAt()
                + SEPARATOR + (hasPosition ? textOf(op.positionSeconds()) : "")
                + SEPARATOR + (hasPosition ? textOf(op.positionPercent()) : "");
        return sha256Hex(canonical);
    }

    private static String textOf(Integer value) {
        return value == null ? "" : value.toString();
    }

    private static String sha256Hex(String text) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash); // lowercase by default
        } catch (NoSuchAlgorithmException e) {
            // Every Java platform must provide SHA-256, so this is a broken runtime and not a recoverable case.
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
