package com.project.online_platform.shared.security;

import java.util.Optional;
import java.util.UUID;

/**
 * Port that lets the security filter ask the user module about an account without depending on it (the same
 * idea as a Go interface declared by the consumer). Implemented by the user module.
 * <p>
 * Implementations must read the current state on every call (no cache), because the answer decides whether an
 * already-issued access token is still honoured.
 */
public interface AccountSessionLookup {

    /**
     * @return the account's state, or empty when no live (not soft-deleted) account has this id. A failure of the
     *         underlying store must surface as an exception, never as an empty result.
     */
    Optional<AccountSession> find(UUID userId);
}
