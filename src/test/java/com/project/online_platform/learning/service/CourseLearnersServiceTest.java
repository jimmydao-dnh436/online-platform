package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.RbacTables;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.shared.security.rbac.RolePermissionRegistry;

/**
 * UC-LRN-06 View learners' progress: the course team of that course, decided by the permission
 * {@code course:learners:read} (V8 gives it to the owner, V16 to teaching assistants) and not by a membership test.
 */
class CourseLearnersServiceTest {

    private static final Pageable PAGE = PageRequest.of(0, 20);

    private final LearningTestStore s = new LearningTestStore();

    @SuppressWarnings("unchecked")
    private CourseLearnersService service(AccessPolicy policy) {
        // No Account module in this unit test: the learner name is then null, which the API allows.
        ObjectProvider<AccountAdministration> accounts = mock(ObjectProvider.class);
        when(accounts.getIfAvailable()).thenReturn(null);
        return new CourseLearnersService(s.enrolments, s.calculator, s.courseApi, accounts, policy);
    }

    private CourseLearnersService service() {
        return service(s.policy);
    }

    /** One ACTIVE enrolment is the page the repository returns for the course. */
    private EnrolmentEntity oneLearnerInTheCourse() {
        EnrolmentEntity enrolment = EnrolmentEntity.enrol(s.learner, s.course, LearningTestStore.NOW);
        when(s.enrolments.findByCourse(any(), any())).thenReturn(new PageImpl<>(List.of(enrolment), PAGE, 1));
        when(s.enrolments.findByCourseAndStatus(any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(enrolment), PAGE, 1));
        return enrolment;
    }

    private static void assertCode(String code, org.junit.jupiter.api.function.Executable call) {
        assertEquals(code, assertThrows(ApiException.class, call).getCode());
    }

    @Test
    void theOwnerSeesTheLearnersWithTheirProgress() {
        oneLearnerInTheCourse();

        var page = service().learners(s.owner, s.course, null, PAGE);

        assertEquals(1, page.getTotalElements());
        var item = page.getContent().get(0);
        assertEquals(s.learner, item.userId());
        assertEquals(EnrolmentStatus.ACTIVE, item.status());
        assertEquals(4, item.totalLessons());
    }

    @Test
    void aTeachingAssistantSeesTheLearnersToo() {
        // UC-LRN-06: "course team only" includes assistants. They hold the permission through V16, not as the owner.
        oneLearnerInTheCourse();

        var page = service().learners(s.assistant, s.course, null, PAGE);

        assertEquals(1, page.getTotalElements());
    }

    @Test
    void aStrangerIsRefusedAndNothingIsRead() {
        oneLearnerInTheCourse();

        assertCode("NOT_COURSE_TEAM", () -> service().learners(UUID.randomUUID(), s.course, null, PAGE));

        // Refused before any enrolment row was queried.
        verify(s.enrolments, never()).findByCourse(any(), any());
        verify(s.enrolments, never()).findByCourseAndStatus(any(), any(), any());
    }

    @Test
    void anEnrolledLearnerIsRefusedBecauseTheStudentRoleHasNoLearnersRead() {
        oneLearnerInTheCourse();

        assertCode("NOT_COURSE_TEAM", () -> service().learners(s.learner, s.course, null, PAGE));
        verify(s.enrolments, never()).findByCourse(any(), any());
    }

    @Test
    void anUnknownCourseIs404BeforeThePermissionIsChecked() {
        assertCode("COURSE_NOT_FOUND", () -> service().learners(s.owner, UUID.randomUUID(), null, PAGE));
    }

    @Test
    void theStatusFilterUsesTheFilteredQuery() {
        oneLearnerInTheCourse();

        service().learners(s.owner, s.course, EnrolmentStatus.COMPLETED, PAGE);

        verify(s.enrolments).findByCourseAndStatus(s.course, EnrolmentStatus.COMPLETED, PAGE);
        verify(s.enrolments, never()).findByCourse(any(), any());
    }

    @Test
    void theMatrixDecidesNotTheCode() {
        // A matrix without the V16 row: the same call now refuses the assistant while the owner still passes.
        RbacTables seed = RbacTestPolicies.seededTables();
        List<RbacTables.Grant> withoutV16 = seed.grants().stream()
                .filter(g -> !(g.roleCode().equals("INSTRUCTOR") && g.permissionCode().equals("course:learners:read")))
                .toList();
        AccessPolicy v8Only = new AccessPolicy(RolePermissionRegistry.fromTables(
                new RbacTables(seed.roles(), seed.permissions(), withoutV16)));
        oneLearnerInTheCourse();

        assertCode("NOT_COURSE_TEAM", () -> service(v8Only).learners(s.assistant, s.course, null, PAGE));
        assertTrue(service(v8Only).learners(s.owner, s.course, null, PAGE).hasContent());
    }
}
