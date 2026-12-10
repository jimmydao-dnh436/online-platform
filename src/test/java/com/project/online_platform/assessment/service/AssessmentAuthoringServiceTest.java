package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.AssessmentSummaryResponse;
import com.project.online_platform.assessment.dto.CreateAssessmentRequest;
import com.project.online_platform.assessment.dto.CreateQuestionRequest;
import com.project.online_platform.assessment.dto.PageResponse;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

@ExtendWith(MockitoExtension.class)
class AssessmentAuthoringServiceTest {

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private CourseApi courseApi;
    @Mock
    private LearningApi learningApi;

    private AssessmentAuthoringService service;

    @BeforeEach
    void setUp() {
        service = new AssessmentAuthoringService(
                assessments,
                questions,
                courseApi,
                learningApi,
                RbacTestPolicies.seededPolicy());
    }

    @Test
    void createGradedAssessmentDefaultsMaxAttemptsToOne() {
        UUID courseId = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(courseRef(courseId, creatorId)));
        when(courseApi.courseRolesOf(courseId, creatorId)).thenReturn(CourseRoles.courseAdmin());
        when(assessments.save(any(AssessmentEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        AssessmentResponse res = service.createAssessment(courseId, creatorId,
                new CreateAssessmentRequest(null, "Midterm Exam", "Desc", AssessmentMode.GRADED, 45, null));

        assertThat(res.mode()).isEqualTo(AssessmentMode.GRADED);
        assertThat(res.status()).isEqualTo(AssessmentStatus.DRAFT);
        assertThat(res.maxAttempts()).isEqualTo(1);
    }

    @Test
    void createAssessmentRejectsLessonFromAnotherCourse() {
        UUID courseId = UUID.randomUUID();
        UUID otherCourseId = UUID.randomUUID();
        UUID lessonId = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(courseRef(courseId, creatorId)));
        when(courseApi.courseRolesOf(courseId, creatorId)).thenReturn(CourseRoles.courseAdmin());
        when(courseApi.findLessons(List.of(lessonId))).thenReturn(Map.of(
                lessonId, new LessonRef(lessonId, otherCourseId, UUID.randomUUID(), "Ch1", 1, 1, "L1", "TEXT", null)));

        assertThatThrownBy(() -> service.createAssessment(courseId, creatorId,
                new CreateAssessmentRequest(lessonId, "Quiz", null, AssessmentMode.PRACTICE, null, null)))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo("INVALID_LESSON");
                });
    }

    @Test
    void addQuestionRecalculatesTotalPoints() {
        UUID courseId = UUID.randomUUID();
        UUID callerId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity assessment = new AssessmentEntity();
        assessment.setId(assessmentId);
        assessment.setCourseId(courseId);
        assessment.setStatus(AssessmentStatus.DRAFT);

        AssessmentQuestionEntity q1 = new AssessmentQuestionEntity();
        q1.setQuestionOrder(1);
        q1.setPoints(new BigDecimal("4.00"));
        AssessmentQuestionEntity q2 = new AssessmentQuestionEntity();
        q2.setQuestionOrder(2);
        q2.setPoints(new BigDecimal("6.00"));

        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
        when(courseApi.courseRolesOf(courseId, callerId)).thenReturn(CourseRoles.courseAdmin());
        when(questions.save(any(AssessmentQuestionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId))
                .thenReturn(List.of(q1), List.of(q1, q2));

        AssessmentResponse res = service.addQuestion(assessmentId, callerId,
                new CreateQuestionRequest(2, QuestionType.ESSAY, "Explain DI", null, null, null, new BigDecimal("6.00")));

        assertThat(res.totalPoints()).isEqualByComparingTo("10.00");
        verify(assessments).save(assessment);
    }

    @Test
    void publishAssessmentRejectsEmptyAssessment() {
        UUID courseId = UUID.randomUUID();
        UUID callerId = UUID.randomUUID();
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity assessment = new AssessmentEntity();
        assessment.setId(assessmentId);
        assessment.setCourseId(courseId);
        assessment.setStatus(AssessmentStatus.DRAFT);

        when(assessments.findByIdForUpdate(assessmentId)).thenReturn(Optional.of(assessment));
        when(courseApi.courseRolesOf(courseId, callerId)).thenReturn(CourseRoles.courseAdmin());
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of());

        assertThatThrownBy(() -> service.publishAssessment(assessmentId, callerId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo("EMPTY_ASSESSMENT");
                });
    }

    @Test
    void listAssessmentsReturnsOnlyPublishedForEnrolledStudentAndIncludesDraftsForCourseAdmin() {
        UUID courseId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        AssessmentEntity published = new AssessmentEntity();
        published.setId(UUID.randomUUID());
        published.setCourseId(courseId);
        published.setTitle("Published Quiz");
        published.setStatus(AssessmentStatus.PUBLISHED);

        AssessmentEntity draft = new AssessmentEntity();
        draft.setId(UUID.randomUUID());
        draft.setCourseId(courseId);
        draft.setTitle("Draft Exam");
        draft.setStatus(AssessmentStatus.DRAFT);

        when(courseApi.findCourse(courseId)).thenReturn(Optional.of(courseRef(courseId, ownerId)));
        when(courseApi.courseRolesOf(courseId, studentId)).thenReturn(CourseRoles.NONE);
        when(learningApi.isEnrolled(studentId, courseId)).thenReturn(true);
        when(assessments.findByCourseIdAndStatus(eq(courseId), eq(AssessmentStatus.PUBLISHED), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(published)));

        PageResponse<AssessmentSummaryResponse> studentPage = service.listAssessments(courseId, studentId, null, 0, 20);
        assertThat(studentPage.content()).hasSize(1);
        assertThat(studentPage.content().get(0).title()).isEqualTo("Published Quiz");

        when(courseApi.courseRolesOf(courseId, ownerId)).thenReturn(CourseRoles.courseAdmin());
        when(assessments.findByCourseId(eq(courseId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(draft, published)));

        PageResponse<AssessmentSummaryResponse> ownerPage = service.listAssessments(courseId, ownerId, null, 0, 20);
        assertThat(ownerPage.content()).hasSize(2);
    }

    private static CourseRef courseRef(UUID courseId, UUID ownerId) {
        return new CourseRef(courseId, "Course Title", "PUBLISHED", ownerId, "Instructor", null);
    }
}