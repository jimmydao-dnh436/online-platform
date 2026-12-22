package com.project.online_platform.user.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.user.UserApi;
import com.project.online_platform.user.UserSummary;
import com.project.online_platform.user.model.AccountStatus;
import com.project.online_platform.user.model.UserEntity;
import com.project.online_platform.user.repository.UserRepository;

/**
 * Implements the public {@link UserApi}. The class is package-private on purpose: other modules only see the
 * interface, and neither entities nor the repository leave the User module.
 * <p>
 * Spring can still instantiate and proxy a package-private class (the CGLIB proxy is generated in the same
 * package), so {@code @Transactional} works as on a public class.
 */
@Service
class UserApiAdapter implements UserApi {

    /**
     * Ids sent to the database per query. PostgreSQL's wire protocol allows at most 32767 bind parameters per
     * statement, and every id in {@code IN (...)} is one parameter. 1000 keeps a wide margin and keeps the
     * statement text small, so a long list from another module cannot make the query fail.
     */
    private static final int CHUNK_SIZE = 1000;

    private final UserRepository users;

    UserApiAdapter(UserRepository users) {
        this.users = users;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> activeUserIds(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        // Dedupe and drop nulls first: a null can never match, and duplicates would only waste parameters.
        List<UUID> distinct = new ArrayList<>(ids.stream().filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        Set<UUID> active = new HashSet<>();
        for (int from = 0; from < distinct.size(); from += CHUNK_SIZE) {
            List<UUID> chunk = distinct.subList(from, Math.min(from + CHUNK_SIZE, distinct.size()));
            active.addAll(users.findIdsByIdInAndStatus(chunk, AccountStatus.ACTIVE));
        }
        return Set.copyOf(active);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(UUID userId) {
        if (userId == null) {
            return false;
        }
        return !activeUserIds(List.of(userId)).isEmpty();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> displayNames(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<UUID> distinct = new ArrayList<>(ids.stream().filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        Map<UUID, String> names = new HashMap<>();
        for (int from = 0; from < distinct.size(); from += CHUNK_SIZE) {
            List<UUID> chunk = distinct.subList(from, Math.min(from + CHUNK_SIZE, distinct.size()));
            users.findDisplayNamesByIdIn(chunk).forEach(row -> names.put(row.getId(), row.getDisplayName()));
        }
        return Map.copyOf(names);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, UserSummary> summaries(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<UUID> distinct = new ArrayList<>(ids.stream().filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new)));
        Map<UUID, UserSummary> summaries = new HashMap<>();
        for (int from = 0; from < distinct.size(); from += CHUNK_SIZE) {
            List<UUID> chunk = distinct.subList(from, Math.min(from + CHUNK_SIZE, distinct.size()));
            users.findSummariesByIdIn(chunk).forEach(row -> summaries.put(row.getId(),
                    new UserSummary(row.getId(), row.getDisplayName(), row.getUsername())));
        }
        return Map.copyOf(summaries);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> findUserId(String email, String username) {
        Optional<UserEntity> user = email != null ? users.findByEmail(email)
                : users.findByUsernameCaseInsensitive(username);
        return user.map(UserEntity::getId);
    }
}
