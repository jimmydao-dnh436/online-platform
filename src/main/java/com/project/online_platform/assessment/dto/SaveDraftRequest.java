package com.project.online_platform.assessment.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Autosave body. {@code revision} is the draft revision the client last saw (0 for a new attempt); the same bounds as
 * {@link SubmitAttemptRequest} limit what one request can make the server store.
 */
public record SaveDraftRequest(
        @NotNull @Min(0) Integer revision,
        @NotNull @Size(max = 500) List<SubmitAttemptRequest.@NotNull @Valid AnswerItem> answers) {
}
