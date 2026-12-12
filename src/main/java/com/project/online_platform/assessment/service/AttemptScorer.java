package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentQuestionEntity;
import com.project.online_platform.assessment.model.AttemptAnswerEntity;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AttemptAnswerRepository;

/**
 * The one place where an open attempt becomes a submitted one: stores an answer row per question, auto-grades the
 * multiple-choice questions and leaves essays ungraded. Shared by the student's submit and the expiry job so that both
 * apply exactly the same grading rule. The caller must already hold the assessment and attempt row locks.
 */
@Component
public class AttemptScorer {

    private final AttemptAnswerRepository answers;
    private final AssessmentAttemptRepository attempts;

    public AttemptScorer(AttemptAnswerRepository answers, AssessmentAttemptRepository attempts) {
        this.answers = answers;
        this.attempts = attempts;
    }

    /**
     * @param answerByQuestion answer text per question id; a question without an entry counts as an empty answer
     * @param submittedAt      the time recorded as the submission time
     */
    public void scoreAndStore(AssessmentAttemptEntity attempt, List<AssessmentQuestionEntity> questionList,
                              Map<UUID, String> answerByQuestion, Instant submittedAt) {
        boolean hasEssay = false;
        BigDecimal totalEarned = BigDecimal.ZERO;
        for (AssessmentQuestionEntity q : questionList) {
            String studentAnswer = answerByQuestion.getOrDefault(q.getId(), "");
            AttemptAnswerEntity entity = new AttemptAnswerEntity();
            entity.setAttemptId(attempt.getId());
            entity.setQuestionId(q.getId());
            entity.setAnswerText(studentAnswer);
            if (q.getQuestionType() == QuestionType.MULTIPLE_CHOICE) {
                boolean correct = q.getCorrectAnswer() != null
                        && q.getCorrectAnswer().trim().equalsIgnoreCase(studentAnswer.trim());
                BigDecimal earned = correct ? q.getPoints() : BigDecimal.ZERO;
                entity.setEarnedPoints(earned);
                totalEarned = totalEarned.add(earned);
            } else {
                hasEssay = true;
                entity.setEarnedPoints(null);
            }
            answers.save(entity);
        }
        attempt.setSubmittedAt(submittedAt);
        attempt.setScore(totalEarned);
        attempt.setStatus(hasEssay ? AttemptStatus.SUBMITTED : AttemptStatus.GRADED);
        attempts.save(attempt);
    }
}
