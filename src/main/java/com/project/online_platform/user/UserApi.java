package com.project.online_platform.user;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Public API of the User module for other modules (modules talk through public interfaces only and pass IDs,
 * never entities). It exists so that the Interaction and Offline modules can ask "is this account usable?"
 * without reading the {@code users} table.
 * <p>
 * An account counts as active only when it is live (not soft-deleted) and its status is {@code ACTIVE}.
 * Unknown ids, {@code LOCKED} accounts and soft-deleted accounts are all treated the same way: not active.
 * The implementation is package-private in {@code user.service}; Spring injects it wherever this interface is
 * requested (the Go equivalent is an exported interface with an unexported struct behind it).
 */
public interface UserApi {

    /**
     * The subset of {@code ids} that belong to live accounts with status {@code ACTIVE}.
     * A null or empty input returns an empty set without querying the database. Unknown, {@code LOCKED} and
     * soft-deleted ids are absent from the result.
     */
    Set<UUID> activeUserIds(Collection<UUID> ids);

    /** True only for a live {@code ACTIVE} account; false for a null, unknown, {@code LOCKED} or deleted id. */
    boolean isActive(UUID userId);

    /**
     * Display names of the live accounts among {@code ids}, in one batched lookup (no per-id queries), so a list
     * screen can show who owns each row without an N+1. Status is irrelevant: a {@code LOCKED} owner still has a
     * name. Unknown and soft-deleted ids are absent from the map, so callers must treat a missing key as "no name".
     * A null or empty input returns an empty map without querying the database.
     */
    Map<UUID, String> displayNames(Collection<UUID> ids);

    /** Like {@link #displayNames(Collection)}, with the username beside the display name. */
    Map<UUID, UserSummary> summaries(Collection<UUID> ids);

    /**
     * The id of the live account with this email (compared exactly, as at login) when {@code email} is given,
     * otherwise with this username (ignoring case). Empty when there is none. The account may be LOCKED; ask
     * {@link #isActive(UUID)}.
     */
    Optional<UUID> findUserId(String email, String username);
}
