package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.dto.AssessmentResponse;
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

@Service
public class AssessmentExecutionService {

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;
    private final AttemptAnswerRepository answers;
    private final Clock clock;

    public AssessmentExecutionService(AssessmentRepository assessments,
                                      AssessmentQuestionRepository questions,
                                      AssessmentAttemptRepository attempts,
                                      AttemptAnswerRepository answers,
                                      Clock clock) {
        this.assessments = assessments;
        this.questions = questions;
        this.attempts = attempts;
        this.answers = answers;
        this.clock = clock;
    }

    /** 1. Học viên bắt đầu làm bài (kiểm tra maxAttempts và ẩn đáp án nếu là GRADED). */
    @Transactional
    public AttemptResponse startAttempt(UUID assessmentId, UUID studentId) {
        AssessmentEntity assessment = findPublishedAssessment(assessmentId);

        if (assessment.getMaxAttempts() != null) {
            long used = attempts.countByAssessmentIdAndStudentId(assessmentId, studentId);
            if (used >= assessment.getMaxAttempts()) {
                throw new ApiException(HttpStatus.FORBIDDEN, "MAX_ATTEMPTS_EXCEEDED",
                        "Maximum attempts reached for this assessment");
            }
        }

        AssessmentAttemptEntity attempt = new AssessmentAttemptEntity();
        attempt.setAssessmentId(assessmentId);
        attempt.setStudentId(studentId);
        attempt.setStatus(AttemptStatus.IN_PROGRESS);
        AssessmentAttemptEntity saved = attempts.save(attempt);

        List<AssessmentResponse.QuestionDto> questionDtos = questions
                .findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)
                .stream()
                .map(q -> assessment.getMode() == AssessmentMode.PRACTICE
                        ? AssessmentResponse.QuestionDto.withAnswer(q)
                        : AssessmentResponse.QuestionDto.withoutAnswer(q))
                .toList();

        return AttemptResponse.from(saved, questionDtos);
    }

    /** 2. Học viên nộp bài: Tự động chấm câu trắc nghiệm; nếu có tự luận thì giữ SUBMITTED chờ chấm. */
    @Transactional
    public AttemptResultResponse submitAttempt(UUID attemptId, UUID studentId, SubmitAttemptRequest req) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));

        if (!attempt.getStudentId().equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ATTEMPT_ALREADY_SUBMITTED", "Attempt has already been submitted");
        }

        AssessmentEntity assessment = findPublishedAssessment(attempt.getAssessmentId());
        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        Map<UUID, String> submittedMap = req.answers().stream()
                .collect(Collectors.toMap(
                        SubmitAttemptRequest.AnswerItem::questionId,
                        a -> a.answerText() == null ? "" : a.answerText(),
                        (a, b) -> b));

        boolean hasEssay = false;
        BigDecimal totalEarned = BigDecimal.ZERO;

        for (AssessmentQuestionEntity q : questionList) {
            String studentAns = submittedMap.getOrDefault(q.getId(), "");
            AttemptAnswerEntity ansEntity = new AttemptAnswerEntity();
            ansEntity.setAttemptId(attemptId);
            ansEntity.setQuestionId(q.getId());
            ansEntity.setAnswerText(studentAns);

            if (q.getQuestionType() == QuestionType.MULTIPLE_CHOICE) {
                boolean isCorrect = q.getCorrectAnswer() != null
                        && q.getCorrectAnswer().trim().equalsIgnoreCase(studentAns.trim());
                BigDecimal earned = isCorrect ? q.getPoints() : BigDecimal.ZERO;
                ansEntity.setEarnedPoints(earned);
                totalEarned = totalEarned.add(earned);
            } else {
                hasEssay = true;
                ansEntity.setEarnedPoints(BigDecimal.ZERO);
            }
            answers.save(ansEntity);
        }

        attempt.setSubmittedAt(Instant.now(clock));
        attempt.setScore(totalEarned);
        attempt.setStatus(hasEssay ? AttemptStatus.SUBMITTED : AttemptStatus.GRADED);
        attempts.save(attempt);

        return buildResult(assessment, attempt, questionList);
    }

    /** 3. Giảng viên / TA chấm điểm câu tự luận (UC-ASM-06). */
    @Transactional
    public AttemptResultResponse gradeEssayQuestions(UUID attemptId, GradeEssayRequest req) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));

        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ATTEMPT_NOT_SUBMITTED", "Cannot grade an in-progress attempt");
        }

        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());
        Map<UUID, AssessmentQuestionEntity> questionMap = questionList.stream()
                .collect(Collectors.toMap(AssessmentQuestionEntity::getId, Function.identity()));

        List<AttemptAnswerEntity> existingAnswers = answers.findByAttemptId(attemptId);
        Map<UUID, AttemptAnswerEntity> answerMap = existingAnswers.stream()
                .collect(Collectors.toMap(AttemptAnswerEntity::getQuestionId, Function.identity()));

        for (GradeEssayRequest.QuestionGrade g : req.grades()) {
            AssessmentQuestionEntity q = questionMap.get(g.questionId());
            if (q == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION", "Question does not belong to this assessment");
            }
            if (g.earnedPoints().compareTo(q.getPoints()) > 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "SCORE_EXCEEDS_MAX",
                        "Earned points cannot exceed question max points (" + q.getPoints() + ")");
            }
            AttemptAnswerEntity ans = answerMap.get(g.questionId());
            if (ans != null) {
                ans.setEarnedPoints(g.earnedPoints());
                ans.setInstructorFeedback(g.instructorFeedback());
                answers.save(ans);
            }
        }

        BigDecimal recalculatedTotal = existingAnswers.stream()
                .map(AttemptAnswerEntity::getEarnedPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        attempt.setScore(recalculatedTotal);
        attempt.setStatus(AttemptStatus.GRADED);
        attempts.save(attempt);

        return buildResult(assessment, attempt, questionList);
    }

    /** 4. Giảng viên công bố điểm chính thức (UC-ASM-06). */
    @Transactional
    public AssessmentResponse publishGrades(UUID assessmentId) {
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        assessment.setGradesPublished(true);
        assessments.save(assessment);

        List<AssessmentResponse.QuestionDto> questionDtos = questions
                .findByAssessmentIdOrderByQuestionOrderAsc(assessmentId)
                .stream()
                .map(AssessmentResponse.QuestionDto::withAnswer)
                .toList();
        return AssessmentResponse.from(assessment, questionDtos);
    }

    /** 5. Học viên xem kết quả: Giấu điểm và đáp án đúng nếu GRADED chưa công bố điểm. */
    @Transactional(readOnly = true)
    public AttemptResultResponse getAttemptResult(UUID attemptId, UUID studentId) {
        AssessmentAttemptEntity attempt = attempts.findById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ATTEMPT_NOT_FOUND", "Attempt not found"));
        if (!attempt.getStudentId().equals(studentId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN_ATTEMPT", "This attempt belongs to another student");
        }
        AssessmentEntity assessment = assessments.findById(attempt.getAssessmentId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        List<AssessmentQuestionEntity> questionList = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessment.getId());

        return buildResult(assessment, attempt, questionList);
    }

    private AttemptResultResponse buildResult(AssessmentEntity assessment,
                                              AssessmentAttemptEntity attempt,
                                              List<AssessmentQuestionEntity> questionList) {
        boolean revealGrades = assessment.getMode() == AssessmentMode.PRACTICE || assessment.isGradesPublished();

        Map<UUID, AttemptAnswerEntity> ansMap = answers.findByAttemptId(attempt.getId()).stream()
                .collect(Collectors.toMap(AttemptAnswerEntity::getQuestionId, Function.identity()));

        List<AttemptResultResponse.QuestionResultDto> detailDtos = new ArrayList<>();
        for (AssessmentQuestionEntity q : questionList) {
            AttemptAnswerEntity ans = ansMap.get(q.getId());
            detailDtos.add(new AttemptResultResponse.QuestionResultDto(
                    q.getId(),
                    q.getQuestionOrder(),
                    q.getQuestionType(),
                    q.getContent(),
                    ans != null ? ans.getAnswerText() : null,
                    revealGrades ? q.getCorrectAnswer() : null,
                    revealGrades ? q.getExplanation() : null,
                    revealGrades && ans != null ? ans.getEarnedPoints() : null,
                    q.getPoints(),
                    revealGrades && ans != null ? ans.getInstructorFeedback() : null));
        }

        return new AttemptResultResponse(
                attempt.getId(),
                assessment.getId(),
                attempt.getStatus(),
                revealGrades,
                revealGrades ? attempt.getScore() : null,
                assessment.getTotalPoints(),
                attempt.getSubmittedAt(),
                detailDtos);
    }

    private AssessmentEntity findPublishedAssessment(UUID assessmentId) {
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        if (assessment.getStatus() != AssessmentStatus.PUBLISHED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ASSESSMENT_NOT_PUBLISHED", "Assessment is not published");
        }
        return assessment;
    }
}