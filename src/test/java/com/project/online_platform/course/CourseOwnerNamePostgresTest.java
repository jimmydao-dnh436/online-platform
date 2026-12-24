package com.project.online_platform.course;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;

import com.project.online_platform.support.HttpPostgresTestBase;

/**
 * The owner's display name travels from the User module (batched {@code UserApi.displayNames}) through the
 * public {@code CourseRef} to the admin course list and to the learner's My Courses cards, and to the public course
 * detail.
 */
@AutoConfigureMockMvc
class CourseOwnerNamePostgresTest extends HttpPostgresTestBase {

    private String adminBearer(UUID admin) {
        return "Bearer " + jwtUtils.generateAccessToken(admin, "admin@example.test", List.of("ADMIN"), 0);
    }

    private String displayNameOf(UUID user) {
        return jdbc.queryForObject("SELECT display_name FROM users WHERE id = ?", String.class, user);
    }

    @Test
    void adminCourseListShowsTheOwnerDisplayName() throws Exception {
        UUID admin = seedUser();
        UUID owner = seedUser();
        UUID course = seedCourse(owner);

        mvc.perform(get("/api/v1/admin/courses").param("q", "Course " + course)
                        .header(HttpHeaders.AUTHORIZATION, adminBearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(course.toString()))
                .andExpect(jsonPath("$.content[0].ownerName").value(displayNameOf(owner)));
    }

    @Test
    void publicCourseDetailNamesTheInstructorWithoutSigningIn() throws Exception {
        UUID owner = seedUser();
        UUID course = seedCourse(owner);

        mvc.perform(get("/api/v1/courses/{slug}", "course-" + course))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.instructorName").value(displayNameOf(owner)));
    }

    @Test
    void myCoursesCardShowsTheOwnerDisplayName() throws Exception {
        UUID owner = seedUser();
        UUID learner = seedUser();
        UUID course = seedCourse(owner);
        enrol(learner, course);

        mvc.perform(get("/api/v1/learning/my-courses").header(HttpHeaders.AUTHORIZATION, bearer(learner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].courseId").value(course.toString()))
                .andExpect(jsonPath("$.content[0].ownerName").value(displayNameOf(owner)));
    }
}
