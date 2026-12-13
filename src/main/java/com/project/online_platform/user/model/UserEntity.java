package com.project.online_platform.user.model;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import jakarta.persistence.Table;
import org.hibernate.annotations.SQLRestriction;


@Entity 
@Table(name = "users")

// Soft delete: every query on this entity ignores accounts whose deleted_at is set.
@SQLRestriction("deleted_at IS NULL")
@Getter
@Setter
@NoArgsConstructor
public class UserEntity {
    
    @Id 
    @GeneratedValue
    @UuidGenerator (style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @Column(name = "username", nullable = false)
    private String username;

    /** Stored exactly as typed; comparisons are case-sensitive. */
    @Column(name = "email", nullable = false)
    private String email;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    /** BCrypt hash. The raw password is never stored or logged. */
    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    // STRING stores the constant name, so reordering the enum cannot corrupt existing rows.
    @Enumerated(EnumType.STRING)
    @Column(name = "platform_role", nullable = false)
    private PlatformRole platformRole = PlatformRole.USER;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private AccountStatus status = AccountStatus.ACTIVE;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // PostgreSQL does not refresh this column on its own, so Hibernate sets it on every update.
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /**
     * Session version, copied into the access token's {@code ver} claim. Never written by an entity flush
     * ({@code updatable = false}): Hibernate updates every column of a loaded entity, so a stale copy could
     * otherwise roll the counter back and revive revoked tokens. It only changes through
     * {@code UserRepository.bumpAuthVersion}, one atomic SQL increment.
     */
    @Column(name = "auth_version", nullable = false, updatable = false)
    private int authVersion;

    /** Set when the account is soft-deleted; null while it is alive. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

}
