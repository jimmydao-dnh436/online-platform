package com.project.online_platform.assessment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.project.online_platform.assessment.dto.AttemptResponse;
import com.project.online_platform.assessment.dto.AttemptResultResponse;
import com.project.online_platform.assessment.dto.GradeEssayRequest;
import com.project.online_platform.assessment.dto.SubmitAttemptRequest;
import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.model.AttemptAnswerEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.assessment.repository.AttemptAnswerRepository;
import com.project.online_platform.pkg.exception.ApiException;

@ExtendWith(MockitoExtension.class)
class AssessmentExecutionServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-03T12:00:00Z");

    @Mock
    private AssessmentRepository assessments;
    @Mock
    private AssessmentQuestionRepository questions;
    @Mock
    private AssessmentAttemptRepository attempts;
    @Mock
    private AttemptAnswerRepository answers;

    private AssessmentExecutionService service;
    private UUID assessmentId;
    private UUID studentId;
    private AssessmentEntity gradedExam;

    @BeforeEach
    void setUp() {
        service = new AssessmentExecutionService(assessments, questions, attempts, answers,
                Clock.fixed(NOW, ZoneOffset.UTC));

        assessmentId = UUID.randomUUID();
        studentId = UUID.randomUUID();

        gradedExam = new AssessmentEntity();
        gradedExam.setId(assessmentId);
        gradedExam.setMode(AssessmentMode.GRADED);
        gradedExam.setStatus(AssessmentStatus.PUBLISHED);
        gradedExam.setMaxAttempts(1);
        gradedExam.setTotalPoints(BigDecimal.TEN);
        gradedExam.setGradesPublished(false);
    }

    @Test
    void startAttemptHidesCorrectAnswersForGradedAssessment() {
        AssessmentQuestionEntity q = mcqQuestion(UUID.randomUUID(), "Tomcat", new BigDecimal("10.00"));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.countByAssessmentIdAndStudentId(assessmentId, studentId)).thenReturn(0L);
        when(attempts.save(any())).thenAnswer(inv -> {
            AssessmentAttemptEntity a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            return a;
        });
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q));

        AttemptResponse response = service.startAttempt(assessmentId, studentId);

        assertThat(response.questions()).hasSize(1);
        assertThat(response.questions().get(0).correctAnswer()).isNull();
        assertThat(response.questions().get(0).explanation()).isNull();
    }

    @Test
    void startAttemptRejectsWhenMaxAttemptsReached() {
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(attempts.countByAssessmentIdAndStudentId(assessmentId, studentId)).thenReturn(1L);

        assertThatThrownBy(() -> service.startAttempt(assessmentId, studentId))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getCode()).isEqualTo("MAX_ATTEMPTS_EXCEEDED");
                });
    }

    @Test
    void submitAttemptAutoGradesMcqAndHidesScoreUntilPublished() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);

        AssessmentQuestionEntity q1 = mcqQuestion(q1Id, "Tomcat", new BigDecimal("5.00"));
        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));

        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of());

        AttemptResultResponse result = service.submitAttempt(attemptId, studentId,
                new SubmitAttemptRequest(List.of(
                        new SubmitAttemptRequest.AnswerItem(q1Id, "tomcat"),
                        new SubmitAttemptRequest.AnswerItem(q2Id, "My essay response"))));

        // Vì có câu tự luận nên status là SUBMITTED, điểm trắc nghiệm đã cộng 5.00 vào DB nhưng ẩn trên response
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getScore()).isEqualByComparingTo("5.00");
        assertThat(result.gradesPublished()).isFalse();
        assertThat(result.totalScore()).isNull();
        assertThat(result.details().get(0).correctAnswer()).isNull();
    }

    @Test
    void gradeEssayAndPublishGradesRevealsFullScoreAndFeedback() {
        UUID attemptId = UUID.randomUUID();
        UUID q1Id = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);
        attempt.setScore(new BigDecimal("5.00"));

        AssessmentQuestionEntity q1 = mcqQuestion(q1Id, "Tomcat", new BigDecimal("5.00"));
        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));

        AttemptAnswerEntity ans1 = new AttemptAnswerEntity();
        ans1.setQuestionId(q1Id);
        ans1.setAnswerText("Tomcat");
        ans1.setEarnedPoints(new BigDecimal("5.00"));

        AttemptAnswerEntity ans2 = new AttemptAnswerEntity();
        ans2.setQuestionId(q2Id);
        ans2.setAnswerText("My essay");
        ans2.setEarnedPoints(BigDecimal.ZERO);

        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q1, q2));
        when(answers.findByAttemptId(attemptId)).thenReturn(List.of(ans1, ans2));

        // 1. Giảng viên chấm câu tự luận được 4.50 điểm
        service.gradeEssayQuestions(attemptId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("4.50"), "Good explanation"))));

        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.GRADED);
        assertThat(attempt.getScore()).isEqualByComparingTo("9.50");

        // 2. Giảng viên công bố điểm
        service.publishGrades(assessmentId);
        assertThat(gradedExam.isGradesPublished()).isTrue();

        // 3. Học viên xem kết quả sau khi công bố -> thấy trọn vẹn 9.50 điểm, đáp án đúng & nhận xét
        AttemptResultResponse finalResult = service.getAttemptResult(attemptId, studentId);
        assertThat(finalResult.gradesPublished()).isTrue();
        assertThat(finalResult.totalScore()).isEqualByComparingTo("9.50");
        assertThat(finalResult.details().get(0).correctAnswer()).isEqualTo("Tomcat");
        assertThat(finalResult.details().get(1).instructorFeedback()).isEqualTo("Good explanation");
    }

    @Test
    void gradeEssayRejectsScoreExceedingQuestionMaxPoints() {
        UUID attemptId = UUID.randomUUID();
        UUID q2Id = UUID.randomUUID();

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setId(attemptId);
        attempt.setAssessmentId(assessmentId);
        attempt.setStatus(AttemptStatus.SUBMITTED);

        AssessmentQuestionEntity q2 = essayQuestion(q2Id, new BigDecimal("5.00"));

        when(attempts.findById(attemptId)).thenReturn(Optional.of(attempt));
        when(assessments.findById(assessmentId)).thenReturn(Optional.of(gradedExam));
        when(questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)).thenReturn(List.of(q2));

        assertThatThrownBy(() -> service.gradeEssayQuestions(attemptId, new GradeEssayRequest(List.of(
                new GradeEssayRequest.QuestionGrade(q2Id, new BigDecimal("6.00"), "Too high")))))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getCode()).isEqualTo("SCORE_EXCEEDS_MAX");
                });
    }

    private static AssessmentQuestionEntity mcqQuestion(UUID id, String correctAnswer, BigDecimal points) {
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(id);
        q.setQuestionOrder(1);
        q.setQuestionType(QuestionType.MULTIPLE_CHOICE);
        q.setContent("Question 1");
        q.setCorrectAnswer(correctAnswer);
        q.setPoints(points);
        return q;
    }

    private static AssessmentQuestionEntity essayQuestion(UUID id, BigDecimal points) {
        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setId(id);
        q.setQuestionOrder(2);
        q.setQuestionType(QuestionType.ESSAY);
        q.setContent("Question 2");
        q.setPoints(points);
        return q;
    }
}