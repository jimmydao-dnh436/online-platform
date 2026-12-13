package com.project.online_platform.assessment.dto;

import java.time.Instant;

/** Result of an autosave: the new revision the client must send next, and when the server stored it. */
public record DraftSavedResponse(int revision, Instant savedAt) {
}
