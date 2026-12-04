package com.project.online_platform.assessment.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public record SubmitAttemptRequest(@NotNull @Valid List<AnswerItem> answers) {

    public record AnswerItem(
            @NotNull UUID questionId,
            String answerText) {
    }
}