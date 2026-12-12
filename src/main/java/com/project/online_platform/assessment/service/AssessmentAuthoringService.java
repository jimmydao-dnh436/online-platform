package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RoleCode;

@Service
public class AssessmentAuthoringService {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    /** Largest value of {@code total_points}, which is NUMERIC(6,2). */
    private static final BigDecimal MAX_TOTAL_POINTS = new BigDecimal("9999.99");
    private static final int MAX_PAGE_SIZE = 50;

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final CourseApi courseApi;
    private final LearningApi learningApi;
    private final AccessPolicy accessPolicy;

    public AssessmentAuthoringService(AssessmentRepository assessments,
                                      AssessmentQuestionRepository questions,
                                      CourseApi courseApi,
                                      LearningApi learningApi,
                                      AccessPolicy accessPolicy) {
        this.assessments = assessments;
        this.questions = questions;
        this.courseApi = courseApi;
        this.learningApi = learningApi;
        this.accessPolicy = accessPolicy;
    }

    @Transactional(readOnly = true)
    public PageResponse<AssessmentSummaryResponse> listAssessments(UUID courseId,
                                                                   UUID callerId,
                                                                   UUID lessonId,
                                                                   int page,
                                                                   int size) {
        courseApi.findCourse(courseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found"));

        CourseRoles roles = courseApi.courseRolesOf(courseId, callerId);
        boolean canSeeDrafts = accessPolicy.allows(roles, Permission.ASSESSMENT_UPDATE)
                || accessPolicy.allows(roles, Permission.ASSESSMENT_GRADE);

        if (!canSeeDrafts) {
            Set<RoleCode> extraRoles = learningApi.isEnrolled(callerId, courseId)
                    ? Set.of(RoleCode.STUDENT)
                    : Set.of();
            if (!accessPolicy.allows(roles, extraRoles, Permission.ASSESSMENT_TAKE)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ASSESSMENT_FORBIDDEN",
                        "You do not have permission to view assessments for this course");
            }
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<AssessmentEntity> resultPage;
        if (canSeeDrafts) {
            resultPage = (lessonId != null)
                    ? assessments.findByCourseIdAndLessonId(courseId, lessonId, pageable)
                    : assessments.findByCourseId(courseId, pageable);
        } else {
            resultPage = (lessonId != null)
                    ? assessments.findByCourseIdAndLessonIdAndStatus(courseId, lessonId, AssessmentStatus.PUBLISHED, pageable)
                    : assessments.findByCourseIdAndStatus(courseId, AssessmentStatus.PUBLISHED, pageable);
        }

        return PageResponse.from(resultPage.map(AssessmentSummaryResponse::from));
    }

    @Transactional
    public AssessmentResponse createAssessment(UUID courseId, UUID creatorId, CreateAssessmentRequest req) {
        courseApi.findCourse(courseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found"));
        requirePermission(courseId, creatorId, Permission.ASSESSMENT_CREATE);

        if (req.lessonId() != null) {
            LessonRef lesson = courseApi.findLessons(List.of(req.lessonId())).get(req.lessonId());
            if (lesson == null || !courseId.equals(lesson.courseId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LESSON",
                        "Lesson does not belong to this course");
            }
        }

        AssessmentEntity entity = new AssessmentEntity();
        entity.setCourseId(courseId);
        entity.setLessonId(req.lessonId());
        entity.setTitle(req.title());
        entity.setDescription(req.description());
        entity.setMode(req.mode());
        entity.setTimeLimitMinutes(req.timeLimitMinutes());
        entity.setMaxAttempts(req.maxAttempts() != null ? req.maxAttempts()
                : (req.mode() == AssessmentMode.GRADED ? 1 : null));
        entity.setCreatedBy(creatorId);
        AssessmentEntity saved = assessments.save(entity);
        return AssessmentResponse.from(saved, List.of());
    }

    @Transactional
    public AssessmentResponse addQuestion(UUID assessmentId, UUID callerId, CreateQuestionRequest req) {
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requirePermission(assessment.getCourseId(), callerId, Permission.ASSESSMENT_UPDATE);

        if (assessment.getStatus() != AssessmentStatus.DRAFT) {
            throw new ApiException(HttpStatus.CONFLICT, "ASSESSMENT_LOCKED",
                    "Cannot modify questions of a published assessment");
        }

        validateQuestionRequest(req);

        List<AssessmentQuestionEntity> existing = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId);
        boolean orderExists = existing.stream().anyMatch(q -> q.getQuestionOrder() == req.questionOrder());
        if (orderExists) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_QUESTION_ORDER",
                    "Question order " + req.questionOrder() + " already exists in this assessment");
        }
        // total_points is NUMERIC(6,2): check before saving so an overflow is a 400 and not a database error.
        BigDecimal newTotal = existing.stream().map(AssessmentQuestionEntity::getPoints)
                .reduce(req.points(), BigDecimal::add);
        if (newTotal.compareTo(MAX_TOTAL_POINTS) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "TOTAL_POINTS_TOO_LARGE",
                    "The total points of an assessment cannot exceed " + MAX_TOTAL_POINTS);
        }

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
    public AssessmentResponse publishAssessment(UUID assessmentId, UUID callerId) {
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ASSESSMENT_NOT_FOUND", "Assessment not found"));
        requirePermission(assessment.getCourseId(), callerId, Permission.ASSESSMENT_PUBLISH);

        List<AssessmentQuestionEntity> allQuestions = questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId);
        if (assessment.getStatus() == AssessmentStatus.PUBLISHED) {
            return AssessmentResponse.from(assessment,
                    allQuestions.stream().map(AssessmentResponse.QuestionDto::withAnswer).toList());
        }

        if (allQuestions.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "EMPTY_ASSESSMENT",
                    "Cannot publish an assessment without questions");
        }
        assessment.setStatus(AssessmentStatus.PUBLISHED);
        assessments.save(assessment);
        return AssessmentResponse.from(assessment,
                allQuestions.stream().map(AssessmentResponse.QuestionDto::withAnswer).toList());
    }

    private void validateQuestionRequest(CreateQuestionRequest req) {
        if (req.questionType() == QuestionType.MULTIPLE_CHOICE) {
            if (req.optionsJson() == null || req.optionsJson().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                        "Multiple-choice questions require non-empty optionsJson");
            }
            if (req.correctAnswer() == null || req.correctAnswer().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CORRECT_ANSWER",
                        "Multiple-choice questions require a correctAnswer");
            }
            List<String> options = parseOptions(req.optionsJson());
            // The answer is compared case-insensitively, so options that differ only by case or surrounding spaces
            // could not be told apart by the key.
            Set<String> seen = new HashSet<>();
            for (String opt : options) {
                if (opt != null && !seen.add(opt.trim().toLowerCase(Locale.ROOT))) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                            "Options must be distinct, ignoring case and surrounding spaces");
                }
            }
            boolean matched = options.stream()
                    .anyMatch(opt -> opt != null && opt.trim().equalsIgnoreCase(req.correctAnswer().trim()));
            if (!matched) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CORRECT_ANSWER",
                        "correctAnswer must match one of the options in optionsJson");
            }
        } else {
            // An essay is graded by hand: a stored key or option list would only be dead data that could leak.
            if (req.correctAnswer() != null && !req.correctAnswer().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CORRECT_ANSWER",
                        "Essay questions cannot have a correctAnswer");
            }
            if (req.optionsJson() != null && !req.optionsJson().isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                        "Essay questions cannot have options");
            }
        }
    }

    private List<String> parseOptions(String optionsJson) {
        try {
            List<String> options = OBJECT_MAPPER.readValue(optionsJson, new TypeReference<>() {});
            if (options == null || options.size() < 2) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                        "optionsJson must be a JSON array with at least 2 options");
            }
            return options;
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                    "optionsJson must be a valid JSON array of strings");
        }
    }

    private void requirePermission(UUID courseId, UUID userId, Permission permission) {
        CourseRoles roles = courseApi.courseRolesOf(courseId, userId);
        if (!accessPolicy.allows(roles, permission)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ASSESSMENT_FORBIDDEN",
                    "You do not have permission to perform this action on this assessment");
        }
    }
}