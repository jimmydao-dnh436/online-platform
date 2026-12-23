package com.project.online_platform.assessment.repository;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;

/** Repository fragment for what a derived or annotated query cannot express. */
public interface AttemptVersioning {

    /**
     * Raises the {@code @Version} of a loaded attempt now, even when none of its own columns change. A grading that only
     * moves points between answers must still make every other grader's copy of the attempt stale.
     */
    void forceVersionIncrement(AssessmentAttemptEntity attempt);
}
