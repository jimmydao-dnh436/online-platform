package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.RbacTables;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;
import com.project.online_platform.shared.security.rbac.RolePermissionRegistry;

/** FR-LRN-11: studying needs an ACTIVE or COMPLETED enrolment and the STUDENT permission {@code learning:study}. */
class LearningContextLoaderTest {

    private final LearningTestStore s = new LearningTestStore();
    private final LearningSettings settings = new LearningSettings(false, 90);

    private LearningContextLoader loader(AccessPolicy policy) {
        return new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, policy);
    }

    /** The default matrix with the learning:study grant of STUDENT removed, as a future migration could do. */
    private AccessPolicy policyWithoutStudy() {
        RbacTables seed = RbacTestPolicies.seededTables();
        var grants = seed.grants().stream()
                .filter(g -> !g.permissionCode().equals("learning:study")).toList();
        return new AccessPolicy(RolePermissionRegistry.fromTables(
                new RbacTables(seed.roles(), seed.permissions(), grants)));
    }

    private EnrolmentEntity enrolActiveLearner() {
        EnrolmentEntity enrolment = EnrolmentEntity.enrol(s.learner, s.course, LearningTestStore.NOW);
        s.enrolmentRows.add(enrolment);
        return enrolment;
    }

    @Test
    void anActiveLearnerLoadsWithTheDefaultMatrix() {
        EnrolmentEntity enrolment = enrolActiveLearner();

        assertSame(enrolment, loader(s.policy).loadForLearner(s.learner, s.course).enrolment());
    }

    @Test
    void aCompletedLearnerLoadsWithTheDefaultMatrix() {
        EnrolmentEntity enrolment = enrolActiveLearner();
        enrolment.completeIfFinished(4, 4, LearningTestStore.NOW);

        assertSame(enrolment, loader(s.policy).loadForLearner(s.learner, s.course).enrolment());
    }

    @Test
    void aLearnerWhoWasNeverEnrolledStillGetsNotEnrolled() {
        ApiException e = assertThrows(ApiException.class,
                () -> loader(s.policy).loadForLearner(UUID.randomUUID(), s.course));

        assertEquals("NOT_ENROLLED", e.getCode());
    }

    @Test
    void aLearnerWhoLeftStillGetsNotEnrolled() {
        enrolActiveLearner().leave();

        ApiException e = assertThrows(ApiException.class, () -> loader(s.policy).loadForLearner(s.learner, s.course));

        assertEquals("NOT_ENROLLED", e.getCode());
    }

    @Test
    void whenTheMatrixRevokesStudyingAnEnrolledLearnerGetsAStable403() {
        enrolActiveLearner();

        ApiException e = assertThrows(ApiException.class,
                () -> loader(policyWithoutStudy()).loadForLearner(s.learner, s.course));

        assertEquals(HttpStatus.FORBIDDEN, e.getStatus());
        assertEquals("STUDY_FORBIDDEN", e.getCode());
    }

    @Test
    void notEnrolledWinsOverTheRevokedPermission() {
        // The enrolment check runs first, so the answer for a stranger does not depend on the matrix.
        ApiException e = assertThrows(ApiException.class,
                () -> loader(policyWithoutStudy()).loadForLearner(UUID.randomUUID(), s.course));

        assertEquals("NOT_ENROLLED", e.getCode());
    }
}
