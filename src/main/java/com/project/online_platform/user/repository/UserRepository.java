package com.project.online_platform.user.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;

/**
 * Queries on live accounts; soft-deleted rows are filtered out by {@code @SQLRestriction} on the entity.
 */
public interface UserRepository extends JpaRepository<UserEntity, UUID> {

    /** Emails are case-sensitive, so the derived query compares them exactly. */
    boolean existsByEmail(String email);

    Optional<UserEntity> findByEmail(String email);

    // The explicit lower(...) matches the index uq_users_username (on lower(username)), so the lookup
    // can use it. The derived "IgnoreCase" query would generate upper(...) and could not.
    @Query("select count(u) > 0 from UserEntity u where lower(u.username) = lower(:username)")
    boolean existsByUsernameCaseInsensitive(@Param("username") String username);

    @Query("select u from UserEntity u where lower(u.username) = lower(:username)")
    Optional<UserEntity> findByUsernameCaseInsensitive(@Param("username") String username);

    /**
     * The subset of {@code ids} whose live account has the given status. Only ids are selected, so no entity is
     * loaded. Soft-deleted rows never match because of the entity's {@code @SQLRestriction}. The caller must keep
     * {@code ids} small enough for the PostgreSQL bind-parameter limit (see UserApiAdapter).
     */
    @Query("select u.id from UserEntity u where u.id in :ids and u.status = :status")
    List<UUID> findIdsByIdInAndStatus(@Param("ids") Collection<UUID> ids, @Param("status") AccountStatus status);

    /** Id and display name only, for batched name lookups of other modules; no entity is loaded. */
    interface DisplayNameRow {
        UUID getId();

        String getDisplayName();
    }

    /** Names of the live accounts among {@code ids} (soft-deleted rows are excluded by the entity restriction). */
    @Query("select u.id as id, u.displayName as displayName from UserEntity u where u.id in :ids")
    List<DisplayNameRow> findDisplayNamesByIdIn(@Param("ids") Collection<UUID> ids);

    /** Id, display name and username only, for batched lookups of other modules. */
    interface SummaryRow {
        UUID getId();

        String getDisplayName();

        String getUsername();
    }

    @Query("select u.id as id, u.displayName as displayName, u.username as username from UserEntity u "
            + "where u.id in :ids")
    List<SummaryRow> findSummariesByIdIn(@Param("ids") Collection<UUID> ids);

    /** Only what a session check needs; no entity is loaded or tracked, so the values are never stale. */
    interface SessionRow {
        AccountStatus getStatus();

        int getAuthVersion();
    }

    /** Status and session version of a live account, by primary key. Soft-deleted rows are not returned. */
    @Query("select u.status as status, u.authVersion as authVersion from UserEntity u where u.id = :id")
    Optional<SessionRow> findSessionRowById(@Param("id") UUID id);

    /**
     * Locks the row of a live account until the transaction ends. Every use case that issues or revokes a token, or
     * changes the account, takes this lock first and reads the account only afterwards, so those use cases run one
     * after another and none of them acts on a state that another one has already replaced.
     * <p>
     * {@code FOR NO KEY UPDATE}: rows that reference the account (new tokens) can still be inserted. Only the id is
     * selected, so no entity is loaded before the lock is held.
     */
    @Query(value = "SELECT id FROM users WHERE id = :id AND deleted_at IS NULL FOR NO KEY UPDATE", nativeQuery = true)
    Optional<UUID> lockById(@Param("id") UUID id);

    /**
     * Increments the session version of the account, which invalidates every access token issued before.
     * <p>
     * This is a single SQL {@code set auth_version = auth_version + 1} on purpose, not
     * {@code user.setAuthVersion(user.getAuthVersion() + 1)} followed by {@code save}: that would be a stale
     * read-modify-write (two concurrent bumps could both write the same value, losing one), and Hibernate writes
     * every column of the entity, so it would also overwrite columns changed by someone else in between. The
     * database applies the increment under the row lock, so concurrent bumps add up.
     * <p>
     * {@code flushAutomatically} writes the pending changes of the same transaction (new password hash, new
     * status) first, and {@code clearAutomatically} drops the now outdated entity from the persistence context;
     * do not use a {@code UserEntity} loaded before this call to read the version afterwards.
     *
     * @return 1 when the account was updated, 0 when no live account has this id
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update UserEntity u set u.authVersion = u.authVersion + 1 where u.id = :id")
    int bumpAuthVersion(@Param("id") UUID id);

    /**
     * Accounts for the administrator's list (FR-ADM-01), newest first. An account matches when its username,
     * email or display name contains {@code text}, ignoring case. Spaces around the text are ignored, and
     * {@code %}, {@code _} and {@code !} match themselves. Null or blank text, or a null status, means no filter
     * on that part.
     */
    default Page<UserEntity> searchForAdministration(String text, AccountStatus status, Pageable pageable) {
        String pattern = text == null || text.isBlank() ? null : containsPattern(text.trim());
        return searchByPattern(pattern, status, pageable);
    }

    /**
     * The query behind {@link #searchForAdministration}; call that method instead. {@code pattern} comes from
     * {@link #containsPattern}, which escapes with the same {@code !} as this query. The database lowers both
     * sides, so it needs a UTF-8 locale to match letters such as "Ễ" and "ễ". Spring Data derives the count
     * query for the page from this one.
     * <p>
     * {@code cast(:pattern as string)}: a null pattern used as the argument of {@code lower(...)} has no type that
     * Hibernate can infer, so it was sent to PostgreSQL as {@code bytea} and the whole request failed with
     * "function lower(bytea) does not exist" (the first list request without a search text after a restart).
     * The cast gives the parameter its type; the {@code :pattern is null} test keeps the "no filter" meaning.
     */
    @Query("""
            select u from UserEntity u
            where (:status is null or u.status = :status)
              and (:pattern is null
                   or lower(u.username) like lower(cast(:pattern as string)) escape '!'
                   or lower(u.email) like lower(cast(:pattern as string)) escape '!'
                   or lower(u.displayName) like lower(cast(:pattern as string)) escape '!')
            order by u.createdAt desc, u.id desc
            """)
    Page<UserEntity> searchByPattern(@Param("pattern") String pattern, @Param("status") AccountStatus status,
            Pageable pageable);

    /**
     * "Contains" as a LIKE pattern: {@code !}, {@code %} and {@code _} are escaped with {@code !}, and the result
     * is wrapped in {@code %}.
     */
    private static String containsPattern(String text) {
        String escaped = text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
