ALTER TABLE assessments
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE assessment_attempts
    ADD COLUMN deadline_at TIMESTAMPTZ,
    ADD COLUMN version     BIGINT NOT NULL DEFAULT 0;

-- D4: earned_points is NULL while an ESSAY question has not been graded yet
ALTER TABLE attempt_answers
    ALTER COLUMN earned_points DROP NOT NULL,
ALTER COLUMN earned_points DROP DEFAULT;

UPDATE attempt_answers aa
SET earned_points = NULL
    FROM assessment_questions aq, assessment_attempts att
WHERE aa.question_id = aq.id
  AND aa.attempt_id = att.id
  AND aq.question_type = 'ESSAY'
  AND att.status = 'SUBMITTED';

CREATE UNIQUE INDEX uq_assessment_questions_order
    ON assessment_questions (assessment_id, question_order);