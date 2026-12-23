package com.project.online_platform.assessment.service;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.HttpStatus;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.project.online_platform.assessment.model.QuestionType;
import com.project.online_platform.shared.error.ApiException;

/**
 * Rules for the content of one question, shared by "add question" and "edit question" so that an edit can never
 * produce a question that creation would have refused.
 */
final class QuestionValidator {

    /** Largest value of {@code total_points}, which is NUMERIC(6,2). */
    static final BigDecimal MAX_TOTAL_POINTS = new BigDecimal("9999.99");

    /** A submission carries at most this many answers (see SubmitAttemptRequest), so no quiz may ask more. */
    static final int MAX_QUESTIONS = 500;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private QuestionValidator() {
    }

    static void validate(QuestionType type, String optionsJson, String correctAnswer) {
        if (type == QuestionType.MULTIPLE_CHOICE) {
            if (optionsJson == null || optionsJson.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                        "Multiple-choice questions require non-empty optionsJson");
            }
            if (correctAnswer == null || correctAnswer.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CORRECT_ANSWER",
                        "Multiple-choice questions require a correctAnswer");
            }
            List<String> options = parseOptions(optionsJson);
            // The answer is compared case-insensitively, so options that differ only by case or surrounding spaces
            // could not be told apart by the key.
            Set<String> seen = new HashSet<>();
            for (String opt : options) {
                if (opt == null || opt.isBlank()) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                            "Options must not be null or blank");
                }
                if (!seen.add(opt.trim().toLowerCase(Locale.ROOT))) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                            "Options must be distinct, ignoring case and surrounding spaces");
                }
            }
            boolean matched = options.stream()
                    .anyMatch(opt -> opt.trim().equalsIgnoreCase(correctAnswer.trim()));
            if (!matched) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CORRECT_ANSWER",
                        "correctAnswer must match one of the options in optionsJson");
            }
        } else {
            // An essay is graded by hand: a stored key or option list would only be dead data that could leak.
            if (correctAnswer != null && !correctAnswer.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CORRECT_ANSWER",
                        "Essay questions cannot have a correctAnswer");
            }
            if (optionsJson != null && !optionsJson.isBlank()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_QUESTION_OPTIONS",
                        "Essay questions cannot have options");
            }
        }
    }

    private static List<String> parseOptions(String optionsJson) {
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
}
