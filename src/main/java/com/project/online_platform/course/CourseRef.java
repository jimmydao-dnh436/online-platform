package com.project.online_platform.course;

import java.util.UUID;

/**
 * Read-only view of a course for other modules.
 *
 * @param visibility DRAFT, PUBLISHED or HIDDEN (BR-CRS-01); a string so other modules do not
 *                   depend on an internal enum
 * @param ownerId    the course owner (BR-CRS-03)
 * @param hiddenByAdmin true when an administrator hid the course, so its owner cannot publish it again
 */
public record CourseRef(
        UUID id,
        String title,
        String visibility,
        UUID ownerId,
        String ownerName,
        String thumbnailUrl,
        boolean hiddenByAdmin) {

    /** A course that no administrator hid. */
    public CourseRef(UUID id, String title, String visibility, UUID ownerId, String ownerName, String thumbnailUrl) {
        this(id, title, visibility, ownerId, ownerName, thumbnailUrl, false);
    }

    public static final String PUBLISHED = "PUBLISHED";
    public static final String HIDDEN = "HIDDEN";

    public boolean isPublished() {
        return PUBLISHED.equals(visibility);
    }
}
