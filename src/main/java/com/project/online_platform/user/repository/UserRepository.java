package com.project.online_platform.user.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
     */
    @Query("""
            select u from UserEntity u
            where (:status is null or u.status = :status)
              and (:pattern is null
                   or lower(u.username) like lower(:pattern) escape '!'
                   or lower(u.email) like lower(:pattern) escape '!'
                   or lower(u.displayName) like lower(:pattern) escape '!')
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
