package com.project.online_platform.course;

/**
 * Outcome of {@link CourseApi#changeVisibilityByAdmin}: the course as it is now, and whether this call really
 * changed it.
 * <p>
 * The flag exists so the Administration module can decide, from the result of the locked write itself, whether to
 * record an audit entry and publish an event. Reading the visibility first and deciding afterwards would let two
 * concurrent administrators both see the old state and both record the same change.
 *
 * @param course  the course after the call (unchanged when {@code changed} is false)
 * @param changed true only when this call changed the course: its visibility, or who is allowed to undo a hide
 * @param previousVisibility the visibility the course had when the lock was taken
 */
public record VisibilityChange(CourseRef course, boolean changed, String previousVisibility) {
}
