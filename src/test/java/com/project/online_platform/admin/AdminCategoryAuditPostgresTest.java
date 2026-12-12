package com.project.online_platform.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.jayway.jsonpath.JsonPath;
import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * Real chain: an administrator creates a category and switches its visibility; after commit the audit listener stores
 * one entry per real change, and {@code GET /admin/audit-log} finds them by the new action names.
 */
@AutoConfigureMockMvc
class AdminCategoryAuditPostgresTest extends HttpPostgresTestBase {

    private UUID admin;
    private String categoryId;

    /** Waits for the listener, then removes the category and the audit rows that reference the seeded admin. */
    @AfterEach
    void removeAuditRows() {
        if (admin == null) {
            return;
        }
        await().atMost(TIMEOUT).until(() -> count("SELECT count(*) FROM event_publication "
                + "WHERE completion_date IS NULL AND serialized_event LIKE ?", "%" + admin + "%") == 0);
        jdbc.update("DELETE FROM event_publication WHERE serialized_event LIKE ?", "%" + admin + "%");
        jdbc.update("DELETE FROM audit_entry_details WHERE audit_entry_id IN "
                + "(SELECT id FROM audit_entries WHERE actor_id = ?)", admin);
        jdbc.update("DELETE FROM audit_entries WHERE actor_id = ?", admin);
        jdbc.update("DELETE FROM categories WHERE created_by = ?", admin);
    }

    private String adminBearer() {
        return "Bearer " + jwtUtils.generateAccessToken(admin, "admin@example.test", List.of("ADMIN"), 0);
    }

    @Test
    void creatingACategoryAndChangingItsVisibilityAreAuditedAndSearchable() throws Exception {
        admin = seedUser();
        String body = mvc.perform(post("/api/v1/categories/add").header(HttpHeaders.AUTHORIZATION, adminBearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Audit " + UUID.randomUUID() + "\",\"status\":\"PUBLIC\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        categoryId = JsonPath.read(body, "$.id");

        mvc.perform(patch("/api/v1/categories/{id}/visibility", categoryId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk());
        // Repeating the same value changes nothing, so it must not add a second entry.
        mvc.perform(patch("/api/v1/categories/{id}/visibility", categoryId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"visibility\":\"PRIVATE\"}"))
                .andExpect(status().isOk());

        await().atMost(TIMEOUT).until(() -> count("SELECT count(*) FROM audit_entries WHERE target_id = ?",
                UUID.fromString(categoryId)) == 2);

        mvc.perform(get("/api/v1/admin/audit-log").param("action", "CATEGORY_CREATED").param("targetId", categoryId)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].targetType").value("CATEGORY"))
                .andExpect(jsonPath("$.content[0].actorId").value(admin.toString()));
        mvc.perform(get("/api/v1/admin/audit-log").param("action", "CATEGORY_VISIBILITY_CHANGED")
                        .param("targetId", categoryId).header(HttpHeaders.AUTHORIZATION, adminBearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].details.from").value("PUBLIC"))
                .andExpect(jsonPath("$.content[0].details.to").value("PRIVATE"));
        assertThat(count("SELECT count(*) FROM audit_entries WHERE target_id = ? AND target_type = 'CATEGORY'",
                UUID.fromString(categoryId))).isEqualTo(2);
    }
}
