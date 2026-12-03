package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.CreateAssessmentRequest;
import com.project.online_platform.assessment.dto.CreateQuestionRequest;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.pkg.exception.ApiException;

@ExtendWith(MockitoExtension.class)
class AssessmentAuthoringServiceTest {

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;

    @InjectMocks
    private AssessmentAuthoringService service;

    @Test
    void createGradedAssessmentDefaultsMaxAttemptsToOne() {
        UUID courseId = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        when(assessments.save(any(AssessmentEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        AssessmentResponse res = service.createAssessment(courseId, creatorId,
                new CreateAssessmentRequest(null, "Midterm Exam", "Desc", AssessmentMode.GRADED, 45, null));

        assertThat(res.mode()).isEqualTo(AssessmentMode.GRADED);
        assertThat(res.status()).isEqualTo(AssessmentStatus.DRAFT);
        assertThat(res.maxAttempts()).isEqualTo(1);
    }

    @Test
    void addQuestionRecalculatesTotalPoints() {
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity assessment = new AssessmentEntity();
        assessment.setId(assessmentId);

        AssessmentQuestionEntity q1 = new AssessmentQuestionEntity();
        q1.setPoints(new BigDecimal("4.00"));
        AssessmentQuestionEntity q2 = new AssessmentQuestionEntity();
        q2.setPoints(new BigDecimal("6.00"));

        when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(questions.save(any(AssessmentQuestionEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));

        AssessmentResponse res = service.addQuestion(assessmentId,
                new CreateQuestionRequest(2, QuestionType.ESSAY, "Explain DI", null, null, null, new BigDecimal("6.00")));

        assertThat(res.totalPoints()).isEqualByComparingTo("10.00");
        verify(assessments).save(assessment);
    }

    @Test
    void publishAssessmentRejectsEmptyAssessment() {
        UUID assessmentId = UUID.randomUUID();
        AssessmentEntity assessment = new AssessmentEntity();
        assessment.setId(assessmentId);

        when(assessments.findById(assessmentId)).thenReturn(Optional.of(assessment));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of());

        assertThatThrownBy(() -> service.publishAssessment(assessmentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo("EMPTY_ASSESSMENT");
                });
    }
}