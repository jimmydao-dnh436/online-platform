package com.project.online_platform.course;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

/** The stand-in used while the Course module is not merged yet. */
class UnavailableCourseApiTest {

    // The concrete type, so the two methods that CourseApi gets later can be called too.
    private final UnavailableCourseApi api = new UnavailableCourseApi();
    private final UUID id = UUID.randomUUID();

    @Test
    void everyMethodAnswersFeatureNotReady() {
        List<Executable> calls = List.of(
                () -> api.findCourse(id),
                () -> api.findCourses(List.of(id)),
                () -> api.findOrderedLessons(id),
                () -> api.findLessons(List.of(id)),
                () -> api.isCourseTeamMember(id, id),
                () -> api.searchCourses("java", null, Pageable.unpaged()),
                () -> api.changeVisibilityByAdmin(id, "HIDDEN"),
                () -> api.canManageCourse(id, id),
                () -> api.canGrade(id, id));
        for (Executable call : calls) {
            ApiException error = assertThrows(ApiException.class, call);
            assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
            assertEquals("FEATURE_NOT_READY", error.getCode());
        }
    }

    @Test
    void isInjectedWhenNoOtherCourseApiExists() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(UnavailableCourseApi.class, NeedsCourseApi.class);
            context.refresh();

            assertInstanceOf(UnavailableCourseApi.class, context.getBean(NeedsCourseApi.class).courseApi);
        }
    }

    @Test
    void givesWayToTheRealImplementation() {
        CourseApi real = mock(CourseApi.class); // stands for the Course module's implementation
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.register(UnavailableCourseApi.class, NeedsCourseApi.class);
            context.registerBean("realCourseApi", CourseApi.class, () -> real);
            context.refresh();

            assertSame(real, context.getBean(NeedsCourseApi.class).courseApi);
        }
    }

    /** Like the Learning and Administration services: receives a CourseApi in its constructor. */
    static class NeedsCourseApi {
        final CourseApi courseApi;

        NeedsCourseApi(CourseApi courseApi) {
            this.courseApi = courseApi;
        }
    }
}
