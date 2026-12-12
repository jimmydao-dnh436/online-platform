package com.project.online_platform.course;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.project.online_platform.shared.web.Pages;

class AdminCourseListingPostgresTest extends CoursePostgresTestBase {

    @Autowired
    private CourseApi courseApi;

    private record Seeded(UUID id, Instant updatedAt) {
    }

    @Test
    void pagesFollowUpdatedAtThenIdDescendingAndNeverOverlap() {
        UUID owner = seedUser();
        UUID category = seedCategory(owner, "PUBLIC");
        String marker = "stable-listing-" + UUID.randomUUID();
        Instant base = Instant.now().minus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        List<Seeded> seeded = new ArrayList<>();
        // Pairs share the same updated_at, so only the id tie-breaker can make their order deterministic.
        for (int i = 0; i < 7; i++) {
            UUID id = seedCourse(owner, category, marker + " " + i, "slug-" + UUID.randomUUID(), "PUBLISHED");
            Instant updatedAt = base.plus(i / 2, ChronoUnit.HOURS);
            jdbc.update("UPDATE courses SET updated_at = ? WHERE id = ?", Timestamp.from(updatedAt), id);
            seeded.add(new Seeded(id, updatedAt));
        }
        // Compare UUIDs by canonical string (unsigned byte order, matching PostgreSQL UUID ordering).
        List<UUID> expected = seeded.stream()
                .sorted(Comparator.comparing(Seeded::updatedAt)
                        .thenComparing(s -> s.id().toString())
                        .reversed())
                .map(Seeded::id)
                .toList();

        List<UUID> paged = new ArrayList<>();
        for (int page = 0; page < 4; page++) {
            courseApi.searchCourses(marker, null, Pages.of(page, 2)).forEach(c -> paged.add(c.id()));
        }

        assertThat(paged).containsExactlyElementsOf(expected);
    }
}