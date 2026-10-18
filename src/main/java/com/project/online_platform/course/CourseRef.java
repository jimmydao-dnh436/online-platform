package com.project.online_platform.course;

import java.util.UUID;

/**
 * Read-only view of a course for other modules.
 *
 * @param visibility DRAFT, PUBLISHED, HIDDEN or ARCHIVED (BR-CRS-01); a string so other modules do not
 *                   depend on an internal enum
 * @param ownerId    the course owner (BR-CRS-03)
 */
public record CourseRef(
        UUID id,
        String title,
        String visibility,
        UUID ownerId,
        String ownerName,
        String thumbnailUrl) {

    public static final String PUBLISHED = "PUBLISHED";
    public static final String HIDDEN = "HIDDEN";

    public boolean isPublished() {
        return PUBLISHED.equals(visibility);
    }
}
