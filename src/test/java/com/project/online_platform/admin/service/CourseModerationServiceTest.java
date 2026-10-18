package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import com.project.online_platform.admin.AdminEvents;
import com.project.online_platform.admin.dto.ChangeCourseVisibilityRequest.Visibility;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.shared.error.ApiException;

/** UC-ADM-02 Moderate courses. */
class CourseModerationServiceTest {

    private final AdminTestSupport t = new AdminTestSupport();
    private final UUID admin = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final Map<UUID, CourseRef> courses = new HashMap<>();
    private final CourseApi courseApi = mock(CourseApi.class);
    private final CourseModerationService service =
            new CourseModerationService(courseApi, t.auditLog, t.events::add, AdminTestSupport.CLOCK);

    CourseModerationServiceTest() {
        when(courseApi.findCourse(any())).thenAnswer(inv -> Optional.ofNullable(courses.get(inv.<UUID>getArgument(0))));
        when(courseApi.changeVisibilityByAdmin(any(), anyString())).thenAnswer(inv -> {
            CourseRef c = courses.get(inv.<UUID>getArgument(0));
            CourseRef changed = new CourseRef(c.id(), c.title(), inv.getArgument(1), c.ownerId(), c.ownerName(), null);
            courses.put(c.id(), changed);
            return changed;
        });
    }

    private UUID course(String visibility) {
        UUID id = UUID.randomUUID();
        courses.put(id, new CourseRef(id, "Course", visibility, owner, "Owner", null));
        return id;
    }

    private static void assertCode(String code, Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void hideAndRestore() {
        UUID id = course("PUBLISHED");
        assertEquals("HIDDEN", service.changeVisibility(admin, id, Visibility.HIDDEN, "copyright").visibility());
        assertEquals("COURSE_HIDDEN", t.lastAudit().getAction());
        assertTrue(t.events.stream().anyMatch(AdminEvents.CourseHiddenByAdmin.class::isInstance));
        assertEquals("PUBLISHED", service.changeVisibility(admin, id, Visibility.PUBLISHED, null).visibility());
        assertEquals("COURSE_RESTORED", t.lastAudit().getAction());
    }

    @Test
    void forbiddenChanges() {
        assertCode("INVALID_VISIBILITY_CHANGE", () -> service.changeVisibility(admin, course("DRAFT"), Visibility.PUBLISHED, null));
        assertCode("INVALID_VISIBILITY_CHANGE", () -> service.changeVisibility(admin, course("ARCHIVED"), Visibility.HIDDEN, null));
        assertCode("COURSE_NOT_FOUND", () -> service.changeVisibility(admin, UUID.randomUUID(), Visibility.HIDDEN, null));
        assertCode("VALIDATION_ERROR", () -> service.search(null, "SECRET", null));
    }

    @Test
    void sameVisibilityIsANoOp() {
        UUID id = course("PUBLISHED");
        service.changeVisibility(admin, id, Visibility.PUBLISHED, null);
        assertTrue(t.auditRows.isEmpty());
    }
}
