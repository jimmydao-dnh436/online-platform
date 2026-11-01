package com.project.online_platform.demo;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;
import com.project.online_platform.shared.error.ApiException;

/** In-memory stand-in for the Account module's AccountAdministration. Demo profile only. */
@Component
@Primary
@Profile("demo")
class DemoAccountAdministration implements AccountAdministration {

    private final Map<UUID, UserAccountView> users = new LinkedHashMap<>();

    DemoAccountAdministration() {
        Instant created = Instant.parse("2026-10-01T08:00:00Z");
        add(DemoData.ADMIN, "admin", "ADMIN", created);
        add(DemoData.LEARNER_AN, "an", "USER", created);
        add(DemoData.LEARNER_BINH, "binh", "USER", created);
        add(DemoData.INSTRUCTOR, "lan", "USER", created);
    }

    private void add(UUID id, String name, String role, Instant created) {
        users.put(id, new UserAccountView(id, name, name + "@example.com", name.toUpperCase(), role, "ACTIVE", created));
    }

    @Override
    public synchronized Page<UserAccountView> searchUsers(String query, String status, Pageable pageable) {
        List<UserAccountView> found = new ArrayList<>();
        for (UserAccountView u : users.values()) {
            String q = query == null ? null : query.toLowerCase();
            boolean textOk = q == null || u.username().contains(q) || u.email().contains(q)
                    || u.displayName().toLowerCase().contains(q);
            if (textOk && (status == null || status.equals(u.status()))) {
                found.add(u);
            }
        }
        return DemoPages.of(found, pageable);
    }

    @Override
    public synchronized Optional<UserAccountView> findUser(UUID userId) {
        return Optional.ofNullable(users.get(userId));
    }

    @Override
    public synchronized UserAccountView changeStatus(UUID userId, String newStatus) {
        UserAccountView old = users.get(userId);
        if (old == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found");
        }
        UserAccountView updated = new UserAccountView(old.id(), old.username(), old.email(), old.displayName(),
                old.platformRole(), newStatus, old.createdAt());
        users.put(userId, updated);
        return updated;
    }
}
