package com.project.online_platform.course.dto.response;

import java.util.UUID;

/** Category option for the public catalogue filter. */
public record CategoryResponse(
    UUID id, String title, String slug
) {
}
