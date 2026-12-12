package com.project.online_platform.assessment.service;

import com.project.online_platform.assessment.dto.AttemptResponse;

/** The attempt returned by "start", and whether this call created it (HTTP 201) or resumed an open one (HTTP 200). */
public record StartAttemptResult(AttemptResponse attempt, boolean created) {
}
