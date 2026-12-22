package com.project.online_platform.shared.security.rbac;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The decision rule, over the default matrix and without a database. */
class AccessPolicyTest {

    private final AccessPolicy policy = RbacTestPolicies.seededPolicy();

    /** Every (role, permission) pair: allowed exactly when the seed gives the permission to the role. */
    static Stream<Arguments> everyRoleAndPermission() {
        Stream.Builder<Arguments> pairs = Stream.builder();
        for (RoleCode role : RoleCode.values()) {
            for (Permission permission : Permission.values()) {
                boolean expected = RbacTestPolicies.EXPECTED_SEED.get(role).contains(permission);
                pairs.add(Arguments.of(role, permission, expected));
            }
        }
        return pairs.build();
    }

    @ParameterizedTest(name = "{0} + {1} -> {2}")
    @MethodSource("everyRoleAndPermission")
    void aSingleRoleHoldsExactlyTheSeededPermissions(RoleCode role, Permission permission, boolean expected) {
        assertEquals(expected, policy.allows(Set.of(role), permission));
    }

    @Test
    void theMatrixCoversEveryRoleAndPermissionOnce() {
        // Guards the parameterised test above: every role against every permission.
        assertEquals(RoleCode.values().length * Permission.values().length, everyRoleAndPermission().count());
        assertEquals(EnumSet.allOf(RoleCode.class), RbacTestPolicies.EXPECTED_SEED.keySet());
    }

    @Test
    void noRolesMeansNoPermission() {
        for (Permission permission : Permission.values()) {
            assertFalse(policy.allows(Set.<RoleCode>of(), permission), permission.code());
        }
    }

    @Test
    void severalRolesTogetherHoldTheUnionOfTheirPermissions() {
        Set<RoleCode> both = EnumSet.of(RoleCode.COURSE_ADMIN, RoleCode.STUDENT);

        // One permission from each role.
        assertTrue(policy.allows(both, Permission.ASSESSMENT_PUBLISH));
        assertTrue(policy.allows(both, Permission.ASSESSMENT_TAKE));
        // A permission neither role holds.
        assertFalse(policy.allows(both, Permission.CATEGORY_MANAGE));
    }

    @Test
    void permissionsOfIsTheUnionAndLeavesTheSeedUntouched() {
        Set<Permission> union = policy.permissionsOf(EnumSet.of(RoleCode.ACCOUNT, RoleCode.ADMIN));

        assertEquals(EnumSet.of(Permission.COURSE_CREATE, Permission.ENROLMENT_SELF,
                Permission.CATEGORY_MANAGE, Permission.COURSE_MODERATE), union);
        // The returned set is a copy: changing it must not change the registry.
        union.clear();
        assertTrue(policy.allows(Set.of(RoleCode.ACCOUNT), Permission.COURSE_CREATE));
    }

    // ---- course scope: COURSE_ADMIN, INSTRUCTOR with can_grade, STUDENT ----

    @Test
    void theCourseCreatorHoldsTheAuthoringAndGradingPermissions() {
        CourseRoles creator = CourseRoles.courseAdmin();

        for (Permission permission : EnumSet.of(Permission.COURSE_UPDATE, Permission.COURSE_CONTENT_UPDATE,
                Permission.COURSE_VISIBILITY, Permission.COURSE_TEAM_MANAGE, Permission.COURSE_LEARNERS_READ,
                Permission.ASSESSMENT_CREATE, Permission.ASSESSMENT_UPDATE, Permission.ASSESSMENT_PUBLISH,
                Permission.ASSESSMENT_GRADE)) {
            assertTrue(policy.allows(creator, permission), permission.code());
        }
        // Taking a test and studying belong to the STUDENT role, not to the creator.
        assertFalse(policy.allows(creator, Permission.ASSESSMENT_TAKE));
        assertFalse(policy.allows(creator, Permission.LEARNING_STUDY));
    }

    @Test
    void anAssistantWithTheGradingFlagMayOnlyGradeAndReadLearners() {
        CourseRoles grader = CourseRoles.instructor(true);

        assertTrue(policy.allows(grader, Permission.ASSESSMENT_GRADE));
        // V16 gives every assistant course:learners:read (UC-LRN-06 is open to the whole course team).
        assertTrue(policy.allows(grader, Permission.COURSE_LEARNERS_READ));
        // V21 lets every assistant remove comments of the course discussion.
        assertTrue(policy.allows(grader, Permission.DISCUSSION_MODERATE));
        // V25 lets every assistant read the content.
        assertTrue(policy.allows(grader, Permission.COURSE_CONTENT_READ));
        for (Permission permission : Permission.values()) {
            if (permission != Permission.ASSESSMENT_GRADE && permission != Permission.COURSE_LEARNERS_READ
                    && permission != Permission.DISCUSSION_MODERATE && permission != Permission.COURSE_CONTENT_READ) {
                assertFalse(policy.allows(grader, permission), permission.code());
            }
        }
    }

    @Test
    void anAssistantWithoutTheGradingFlagMayOnlyReadLearnersAndModerateComments() {
        CourseRoles assistant = CourseRoles.instructor(false);

        assertTrue(policy.allows(assistant, Permission.COURSE_LEARNERS_READ));
        assertTrue(policy.allows(assistant, Permission.DISCUSSION_MODERATE));
        assertTrue(policy.allows(assistant, Permission.COURSE_CONTENT_READ));
        for (Permission permission : Permission.values()) {
            if (permission != Permission.COURSE_LEARNERS_READ && permission != Permission.DISCUSSION_MODERATE
                    && permission != Permission.COURSE_CONTENT_READ) {
                assertFalse(policy.allows(assistant, permission), permission.code());
            }
        }
        // The one grant must not widen management: the owner-only course:update (behind canManageCourse) stays closed.
        assertFalse(policy.allows(assistant, Permission.COURSE_UPDATE));
    }

    @Test
    void noRoleInTheCourseHoldsNoCoursePermission() {
        for (Permission permission : Permission.values()) {
            assertFalse(policy.allows(CourseRoles.NONE, permission), permission.code());
        }
    }

    @Test
    void aStudentRoleFromAnotherModuleIsAddedByTheCaller() {
        // Learning knows enrolments, Course knows the team; the caller combines them.
        Set<RoleCode> enrolled = Set.of(RoleCode.STUDENT);

        assertTrue(policy.allows(CourseRoles.NONE, enrolled, Permission.ASSESSMENT_TAKE));
        assertFalse(policy.allows(CourseRoles.NONE, enrolled, Permission.ASSESSMENT_GRADE));
        // An enrolled assistant with the flag can both take tests and grade.
        assertTrue(policy.allows(CourseRoles.instructor(true), enrolled, Permission.ASSESSMENT_GRADE));
        assertTrue(policy.allows(CourseRoles.instructor(true), enrolled, Permission.ASSESSMENT_TAKE));
        // A PLATFORM role may never be smuggled into a course-scope check via extraRoles.
        assertThrows(IllegalArgumentException.class,
                () -> policy.allows(CourseRoles.NONE, Set.of(RoleCode.ADMIN), Permission.CATEGORY_MANAGE));
    }

    @Test
    void aMatrixChangeTakesEffectWithoutTouchingTheCaller() {
        // Move assessment:grade from nobody to every INSTRUCTOR, as the V8 comment describes: the caller
        // (allows(courseRoles, ASSESSMENT_GRADE)) is the same code and only the data changed.
        RbacTables seed = RbacTestPolicies.seededTables();
        var grants = new ArrayList<>(seed.grants());
        grants.add(new RbacTables.Grant("INSTRUCTOR", "assessment:grade"));
        AccessPolicy changed = new AccessPolicy(RolePermissionRegistry.fromTables(
                new RbacTables(seed.roles(), seed.permissions(), grants)));

        assertFalse(policy.allows(CourseRoles.instructor(false), Permission.ASSESSMENT_GRADE));
        assertTrue(changed.allows(CourseRoles.instructor(false), Permission.ASSESSMENT_GRADE));
    }

    // ---- CourseRoles invariants ----

    @Test
    void theGradingFlagIsDroppedWhenTheUserIsNotAnInstructor() {
        assertFalse(new CourseRoles(Set.of(RoleCode.COURSE_ADMIN), true).canGrade());
        assertFalse(new CourseRoles(Set.of(), true).canGrade());
        assertTrue(new CourseRoles(Set.of(RoleCode.INSTRUCTOR), true).canGrade());
    }

    @Test
    void aPlatformRoleIsNotACourseRole() {
        assertThrows(IllegalArgumentException.class, () -> new CourseRoles(Set.of(RoleCode.ADMIN), false));
    }

    @Test
    void teamMembershipMeansHoldingAnyCourseRole() {
        assertTrue(CourseRoles.courseAdmin().isTeamMember());
        assertTrue(CourseRoles.instructor(false).isTeamMember());
        assertFalse(CourseRoles.NONE.isTeamMember());
        // A student is not a team member, even though the role set is no longer empty.
        CourseRoles student = CourseRoles.NONE.with(RoleCode.STUDENT);
        assertTrue(student.roles().contains(RoleCode.STUDENT));
        assertFalse(student.isTeamMember());
    }
}
