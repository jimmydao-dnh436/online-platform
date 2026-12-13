package com.project.online_platform.learning;

/** Lifecycle of an enrolment. */
public enum EnrolmentStatus {
    /** The learner is studying the course. */
    ACTIVE,
    /** Every lesson of the course is completed (FR-LRN-10). */
    COMPLETED,
    /** The learner left the course; progress is kept and restored on re-enrolment (OQ-05). */
    DROPPED
}
