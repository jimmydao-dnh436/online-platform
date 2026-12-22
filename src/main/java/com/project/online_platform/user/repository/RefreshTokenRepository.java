package com.project.online_platform.user.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.user.model.RefreshTokenEntity;
import com.project.online_platform.user.model.RevocationReason;

/**
 * Storage of refresh-token hashes.
 * <p>
 * The three {@code update} queries run as one SQL statement each and bypass the persistence context, so an
 * entity loaded earlier in the same transaction keeps its old {@code revokedAt}. Callers must not read that
 * entity again after revoking.
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {

    /** Lookup by the SHA-256 hash of the raw token; served by the unique index {@code uq_refresh_tokens_hash}. */
    Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

    /** The owner of a token, without loading the row: the caller locks the account first and only then reads it. */
    @Query("select t.userId from RefreshTokenEntity t where t.tokenHash = :hash")
    Optional<UUID> findUserIdByTokenHash(@Param("hash") String hash);

    /**
     * Revokes one token, but only if nobody revoked it already.
     *
     * @return 1 when this call revoked it, 0 when the token was already revoked (another request won the race)
     */
    @Modifying
    @Query("update RefreshTokenEntity t set t.revokedAt = :now, t.revokedReason = :reason "
            + "where t.id = :id and t.revokedAt is null")
    int revokeIfActive(@Param("id") UUID id, @Param("now") Instant now, @Param("reason") RevocationReason reason);

    /**
     * Revokes every token of a user that is still usable (reuse detected, password changed or reset, or the account
     * was locked by an administrator). Returns how many rows changed.
     */
    @Modifying
    @Query("update RefreshTokenEntity t set t.revokedAt = :now, t.revokedReason = :reason "
            + "where t.userId = :userId and t.revokedAt is null")
    int revokeAllActiveOfUser(@Param("userId") UUID userId, @Param("now") Instant now,
            @Param("reason") RevocationReason reason);

    /** Revokes the token with this hash if it is still usable (logout). Returns 0 or 1. */
    @Modifying
    @Query("update RefreshTokenEntity t set t.revokedAt = :now, t.revokedReason = :reason "
            + "where t.tokenHash = :hash and t.revokedAt is null")
    int revokeActiveByHash(@Param("hash") String hash, @Param("now") Instant now,
            @Param("reason") RevocationReason reason);

    /**
     * Deletes up to {@code batch} tokens that are useless for good: expired, or revoked, before {@code cutoff}.
     * The limit keeps each statement (and its row locks) short; the caller repeats until fewer than {@code batch}
     * rows are deleted. Native SQL because JPQL has no {@code LIMIT} in a delete.
     *
     * @return how many rows were deleted
     */
    @Modifying
    @Query(value = "DELETE FROM refresh_tokens WHERE id IN (SELECT id FROM refresh_tokens "
            + "WHERE expires_at < :cutoff OR revoked_at < :cutoff LIMIT :batch)", nativeQuery = true)
    int deleteStaleBatch(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
