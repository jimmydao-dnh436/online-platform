package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.UpdateAssessmentRequest;
import com.project.online_platform.assessment.dto.UpdateQuestionRequest;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

@ExtendWith(MockitoExtension.class)
class AssessmentDraftEditingServiceTest {

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private CourseApi courseApi;
    @Mock
    private LearningApi learningApi;

    private AssessmentDraftEditingService service;
    private final UUID courseId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();
    private AssessmentEntity assessment;
    private AssessmentQuestionEntity mcq;
    private AssessmentQuestionEntity essay;

    @BeforeEach
    void setUp() {
        service = new AssessmentDraftEditingService(assessments, questions,
                new AssessmentAccess(courseApi, learningApi, RbacTestPolicies.seededPolicy()));
        assessment = new AssessmentEntity();
        assessment.setId(UUID.randomUUID());
        assessment.setCourseId(courseId);
        assessment.setTitle("Old");
        assessment.setStatus(AssessmentStatus.DRAFT);
        mcq = question(1, QuestionType.MULTIPLE_CHOICE, "2.00");
        mcq.setOptionsJson("[\"A\",\"B\"]");
        mcq.setCorrectAnswer("A");
        essay = question(2, QuestionType.ESSAY, "3.00");
        lenient().when(assessments.findByIdForUpdate(assessment.getId())).thenReturn(Optional.of(assessment));
        lenient().when(courseApi.courseRolesOf(courseId, ownerId)).thenReturn(CourseRoles.courseAdmin());
        lenient().when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId()))
                .thenReturn(List.of(mcq, essay));
    }

    private static AssessmentQuestionEntity question(int order, QuestionType type, String points) {
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(UUID.randomUUID());
        q.setQuestionOrder(order);
        q.setQuestionType(type);
        q.setContent("Question " + order);
        q.setPoints(new BigDecimal(points));
        return q;
    }

    private static UpdateQuestionRequest points(String value) {
        return new UpdateQuestionRequest(null, null, null, null, null, null, new BigDecimal(value));
    }

    private String codeOf(Runnable action) {
        return catchThrowableOfType(ApiException.class, action::run).getCode();
    }

    @Test
    void anAbsentFieldKeepsItsValueAndABlankDescriptionClearsIt() {
        assessment.setDescription("text");
        assessment.setMaxAttempts(2);

        AssessmentResponse response = service.updateAssessment(assessment.getId(), ownerId,
                new UpdateAssessmentRequest(null, " ", 15, null));

        assertThat(response.title()).isEqualTo("Old");
        assertThat(response.description()).isNull();
        assertThat(response.timeLimitMinutes()).isEqualTo(15);
        assertThat(response.maxAttempts()).isEqualTo(2);
    }

    @Test
    void aPublishedAssessmentRefusesEveryEditAndSavesNothing() {
        assessment.setStatus(AssessmentStatus.PUBLISHED);

        assertThat(codeOf(() -> service.updateAssessment(assessment.getId(), ownerId,
                new UpdateAssessmentRequest("x", null, null, null)))).isEqualTo("ASSESSMENT_LOCKED");
        assertThat(codeOf(() -> service.updateQuestion(assessment.getId(), mcq.getId(), ownerId, points("1"))))
                .isEqualTo("ASSESSMENT_LOCKED");
        assertThat(codeOf(() -> service.deleteQuestion(assessment.getId(), mcq.getId(), ownerId)))
                .isEqualTo("ASSESSMENT_LOCKED");
        verify(assessments, never()).save(any());
    }

    @Test
    void aCallerWithoutTheUpdatePermissionIsRefused() {
        UUID stranger = UUID.randomUUID();
        when(courseApi.courseRolesOf(courseId, stranger)).thenReturn(CourseRoles.NONE);
        when(assessments.findById(assessment.getId())).thenReturn(Optional.of(assessment));

        assertThat(codeOf(() -> service.deleteQuestion(assessment.getId(), mcq.getId(), stranger)))
                .isEqualTo("ASSESSMENT_FORBIDDEN");
        assertThat(codeOf(() -> service.authoringView(assessment.getId(), stranger))).isEqualTo("ASSESSMENT_FORBIDDEN");
    }

    @Test
    void changingThePointsRecalculatesTheTotalAndAnOverflowIsRefused() {
        service.updateQuestion(assessment.getId(), essay.getId(), ownerId, points("4.50"));
        assertThat(assessment.getTotalPoints()).isEqualByComparingTo("6.50");

        assertThat(codeOf(() -> service.updateQuestion(assessment.getId(), essay.getId(), ownerId, points("9999.00"))))
                .isEqualTo("TOTAL_POINTS_TOO_LARGE");
    }

    @Test
    void turningAMultipleChoiceIntoAnEssayNeedsItsKeyAndOptionsCleared() {
        assertThat(codeOf(() -> service.updateQuestion(assessment.getId(), mcq.getId(), ownerId,
                new UpdateQuestionRequest(null, QuestionType.ESSAY, null, null, null, null, null))))
                .isEqualTo("INVALID_CORRECT_ANSWER");

        service.updateQuestion(assessment.getId(), mcq.getId(), ownerId,
                new UpdateQuestionRequest(null, QuestionType.ESSAY, null, " ", " ", null, null));

        assertThat(mcq.getQuestionType()).isEqualTo(QuestionType.ESSAY);
        assertThat(mcq.getOptionsJson()).isNull();
        assertThat(mcq.getCorrectAnswer()).isNull();
    }

    @Test
    void aQuestionOrderAlreadyUsedByAnotherQuestionIsRefusedButItsOwnOrderIsFine() {
        assertThat(codeOf(() -> service.updateQuestion(assessment.getId(), essay.getId(), ownerId,
                new UpdateQuestionRequest(1, null, null, null, null, null, null)))).isEqualTo("DUPLICATE_QUESTION_ORDER");

        service.updateQuestion(assessment.getId(), essay.getId(), ownerId,
                new UpdateQuestionRequest(2, null, null, null, null, null, null));
    }

    @Test
    void deletingAQuestionRecalculatesTheTotalAndAnUnknownQuestionIsNotFound() {
        service.deleteQuestion(assessment.getId(), mcq.getId(), ownerId);

        verify(questions).delete(mcq);
        assertThat(assessment.getTotalPoints()).isEqualByComparingTo("3.00");
        assertThat(codeOf(() -> service.deleteQuestion(assessment.getId(), UUID.randomUUID(), ownerId)))
                .isEqualTo("QUESTION_NOT_FOUND");
    }
}
