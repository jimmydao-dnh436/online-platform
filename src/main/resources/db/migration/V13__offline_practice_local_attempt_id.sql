ALTER TABLE assessment_attempts
    ADD COLUMN local_attempt_id UUID;

CREATE UNIQUE INDEX uq_assessment_attempts_student_local
    ON assessment_attempts (student_id, local_attempt_id)
    WHERE local_attempt_id IS NOT NULL;