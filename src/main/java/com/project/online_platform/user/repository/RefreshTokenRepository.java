package com.project.online_platform.user.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.user.model.RefreshTokenEntity;

/** Storage of refresh-token hashes. Lookup and revocation methods are added with /refresh and /logout. */
public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {
}
