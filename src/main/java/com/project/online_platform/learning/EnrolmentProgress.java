package com.project.online_platform.learning;

import com.project.online_platform.learning.entity.ProgressMath;

/** Progress of one enrolment. Calculated when it is read and never stored (BR-LRN-01). */
public record EnrolmentProgress(int completedLessons, int totalLessons, int percent) {

    public static EnrolmentProgress of(int completedLessons, int totalLessons) {
        return new EnrolmentProgress(completedLessons, totalLessons, ProgressMath.percent(completedLessons, totalLessons));
    }
}
