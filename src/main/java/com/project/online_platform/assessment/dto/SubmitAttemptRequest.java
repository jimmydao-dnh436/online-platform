package com.project.online_platform.assessment.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** At most 500 answers and 20000 characters per answer: bounds what one request can make the server store. */
public record SubmitAttemptRequest(@NotNull @Size(max = 500) List<@NotNull @Valid AnswerItem> answers) {

    public record AnswerItem(
            @NotNull UUID questionId,
            @Size(max = 20000) String answerText) {
    }
}