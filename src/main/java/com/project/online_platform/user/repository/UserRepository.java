package com.project.online_platform.user.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
