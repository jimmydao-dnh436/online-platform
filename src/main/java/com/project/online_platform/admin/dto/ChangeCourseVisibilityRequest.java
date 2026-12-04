package com.project.online_platform.admin.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Body of PATCH /api/v1/admin/courses/{courseId}/visibility (FR-ADM-04): hide, or restore to published. */
public record ChangeCourseVisibilityRequest(@NotNull Visibility visibility, @Size(max = 500) String reason) {

    public enum Visibility {
        HIDDEN,
        PUBLISHED
    }
}
