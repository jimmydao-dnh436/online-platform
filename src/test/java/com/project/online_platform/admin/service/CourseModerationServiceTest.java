package com.project.online_platform.admin.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;

import com.project.online_platform.admin.AdminEvents;
import com.project.online_platform.admin.dto.ChangeCourseVisibilityRequest.Visibility;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.VisibilityChange;
import com.project.online_platform.shared.error.ApiException;

/**
 * UC-ADM-02 Moderate courses. The transition rules belong to the Course module; here the course API is a small
 * fake that only reports whether the visibility differed, so these tests check what this service does with that
 * answer: audit and event exactly when a change happened, and never otherwise.
 */
class CourseModerationServiceTest {

    private final AdminTestSupport t = new AdminTestSupport();
    private final UUID admin = UUID.randomUUID();
    private final UUID owner = UUID.randomUUID();
    private final Map<UUID, CourseRef> courses = new HashMap<>();
    private final CourseApi courseApi = mock(CourseApi.class);
    private final CourseModerationService service =
            new CourseModerationService(courseApi, t.auditLog, t.events::add, AdminTestSupport.CLOCK);

    CourseModerationServiceTest() {
        when(courseApi.changeVisibilityByAdmin(any(), anyString())).thenAnswer(inv -> {
            CourseRef c = courses.get(inv.<UUID>getArgument(0));
            if (c == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found");
            }
            String target = inv.getArgument(1);
            if (c.visibility().equals(target)) {
                return new VisibilityChange(c, false, c.visibility());
            }
            CourseRef changed = new CourseRef(c.id(), c.title(), target, c.ownerId(), c.ownerName(), null);
            courses.put(c.id(), changed);
            return new VisibilityChange(changed, true, c.visibility());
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
    void hideAndRestoreAreAuditedWithBeforeAndAfter() {
        UUID id = course("PUBLISHED");

        assertEquals("HIDDEN", service.changeVisibility(admin, id, Visibility.HIDDEN, "copyright").visibility());
        assertEquals("COURSE_HIDDEN", t.lastAudit().getAction());
        assertEquals(Map.of("before", "PUBLISHED", "after", "HIDDEN"), t.lastAudit().getDetails());
        AdminEvents.CourseHiddenByAdmin hidden = t.events.stream()
                .filter(AdminEvents.CourseHiddenByAdmin.class::isInstance)
                .map(AdminEvents.CourseHiddenByAdmin.class::cast).findFirst().orElseThrow();
        // The owner to notify comes from the course the Course module returned.
        assertEquals(owner, hidden.ownerId());
        assertEquals(id, hidden.courseId());
        assertEquals("copyright", hidden.reason());

        assertEquals("PUBLISHED", service.changeVisibility(admin, id, Visibility.PUBLISHED, null).visibility());
        assertEquals("COURSE_RESTORED", t.lastAudit().getAction());
        assertEquals(Map.of("before", "HIDDEN", "after", "PUBLISHED"), t.lastAudit().getDetails());
        // Restoring announces nothing: only the hide has a listener that notifies the owner.
        assertEquals(1, t.events.size());
    }

    @Test
    void repeatingTheSameVisibilityWritesNoAuditEntryAndPublishesNoEvent() {
        UUID id = course("PUBLISHED");
        service.changeVisibility(admin, id, Visibility.HIDDEN, "first");
        int audits = t.auditRows.size();
        int events = t.events.size();

        CourseRef again = service.changeVisibility(admin, id, Visibility.HIDDEN, "second");

        assertEquals("HIDDEN", again.visibility());
        assertEquals(audits, t.auditRows.size());
        assertEquals(events, t.events.size());

        UUID alreadyPublished = course("PUBLISHED");
        service.changeVisibility(admin, alreadyPublished, Visibility.PUBLISHED, null);
        assertEquals(audits, t.auditRows.size());
        assertEquals(events, t.events.size());
    }

    @Test
    void theRulesOfTheCourseModuleAreNotRepeatedHereAndTheirErrorsPropagateWithoutAudit() {
        UUID id = course("DRAFT");
        when(courseApi.changeVisibilityByAdmin(id, "HIDDEN"))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "INVALID_VISIBILITY_CHANGE", "no draft hide"));
        when(courseApi.changeVisibilityByAdmin(id, "PUBLISHED"))
                .thenThrow(new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_HIDDEN_BY_ADMIN", "owner hid it"));

        assertCode("INVALID_VISIBILITY_CHANGE", () -> service.changeVisibility(admin, id, Visibility.HIDDEN, null));
        assertCode("COURSE_NOT_HIDDEN_BY_ADMIN",
                () -> service.changeVisibility(admin, id, Visibility.PUBLISHED, null));
        assertCode("COURSE_NOT_FOUND", () -> service.changeVisibility(admin, UUID.randomUUID(), Visibility.HIDDEN, null));

        assertTrue(t.auditRows.isEmpty());
        assertTrue(t.events.isEmpty());
    }

    @Test
    void theCourseIsNotReadBeforeTheLockedChange() {
        UUID id = course("PUBLISHED");

        service.changeVisibility(admin, id, Visibility.HIDDEN, null);

        // The old flow read the visibility first, outside the lock, which let two admins both see PUBLISHED.
        verify(courseApi, never()).findCourse(any());
    }

    @Test
    void aMissingTargetIsAValidationError() {
        assertCode("VALIDATION_ERROR", () -> service.changeVisibility(admin, course("PUBLISHED"), null, null));
        assertCode("VALIDATION_ERROR", () -> service.search(null, "SECRET", null));
    }
}
