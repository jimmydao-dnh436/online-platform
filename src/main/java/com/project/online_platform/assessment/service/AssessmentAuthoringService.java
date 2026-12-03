package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.assessment.dto.AssessmentResponse;
import com.project.online_platform.assessment.dto.CreateAssessmentRequest;
import com.project.online_platform.assessment.dto.CreateQuestionRequest;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;
import com.project.online_platform.pkg.exception.ApiException;

@Service
public class AssessmentAuthoringService {

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;

    public AssessmentAuthoringService(AssessmentRepository assessments, AssessmentQuestionRepository questions) {
        this.assessments = assessments;
        this.questions = questions;
    }

    @Transactional
    public AssessmentResponse createAssessment(UUID courseId, UUID creatorId, CreateAssessmentRequest req) {
        AssessmentEntity entity = new AssessmentEntity();
        entity.setCourseId(courseId);
        entity.setLessonId(req.lessonId());
        entity.setTitle(req.title());
        entity.setDescription(req.description());
        entity.setMode(req.mode());
        entity.setTimeLimitMinutes(req.timeLimitMinutes());
        // Bài thi GRADED mặc định giới hạn 1 lần làm nếu không truyền; PRACTICE không giới hạn
        entity.setMaxAttempts(req.maxAttempts() != null ? req.maxAttempts()
                : (req.mode() == AssessmentMode.GRADED ? 1 : null));
        entity.setCreatedBy(creatorId);
        AssessmentEntity saved = assessments.save(entity);
        return AssessmentResponse.from(saved, List.of());
    }

    @Transactional
    public AssessmentResponse addQuestion(UUID assessmentId, CreateQuestionRequest req) {
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));

        AssessmentQuestionEntity q = new AssessmentQuestionEntity();
        q.setAssessmentId(assessmentId);
        q.setQuestionOrder(req.questionOrder());
        q.setQuestionType(req.questionType());
        q.setContent(req.content());
        q.setOptionsJson(req.optionsJson());
        q.setCorrectAnswer(req.correctAnswer());
        q.setExplanation(req.explanation());
        q.setPoints(req.points());
        questions.save(q);

        List<AssessmentQuestionEntity> allQuestions = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId);
        BigDecimal total = allQuestions.stream()
                .map(AssessmentQuestionEntity::getPoints)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assessment.setTotalPoints(total);
        assessments.save(assessment);

        return AssessmentResponse.from(assessment,
                allQuestions.stream().map(AssessmentResponse.QuestionDto::withAnswer).toList());
    }

    @Transactional
    public AssessmentResponse publishAssessment(UUID assessmentId) {
        AssessmentEntity assessment = assessments.findById(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        List<AssessmentQuestionEntity> allQuestions = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId);
        if (allQuestions.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_ASSESSMENT", "Cannot publish an assessment without questions");
        }
        assessment.setStatus(AssessmentStatus.PUBLISHED);
        assessments.save(assessment);
        return AssessmentResponse.from(assessment,
                allQuestions.stream().map(AssessmentResponse.QuestionDto::withAnswer).toList());
    }
}