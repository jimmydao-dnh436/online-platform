package com.project.online_platform.user.repository;

import com.project.online_platform.user.model.PasswordResetTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetTokenEntity, UUID> {

    Optional<PasswordResetTokenEntity> findByTokenHash(String tokenHash);

    @Modifying
    @Query("update PasswordResetTokenEntity t set t.usedAt = :now where t.id = :id and t.usedAt is null")
    int markAsUsedIfActive(@Param("id") UUID id, @Param("now") Instant now);

    @Modifying
    @Query("update PasswordResetTokenEntity t set t.usedAt = :now where t.userId = :userId and t.usedAt is null")
    int invalidateActiveOfUser(@Param("userId") UUID userId, @Param("now") Instant now);

    /** Same bounded delete as for refresh tokens: expired, or used, before {@code cutoff}. Returns the rows deleted. */
    @Modifying
    @Query(value = "DELETE FROM password_reset_tokens WHERE id IN (SELECT id FROM password_reset_tokens "
            + "WHERE expires_at < :cutoff OR used_at < :cutoff LIMIT :batch)", nativeQuery = true)
    int deleteStaleBatch(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
