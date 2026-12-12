-- Autosave: the answers a student has typed so far, kept on the attempt row so that one conditional UPDATE can
-- store them atomically. A draft is not a submission: attempt_answers is still written only by submit/auto-submit.
-- draft_answers is a JSON object {"<questionId>": "<answer text>"}; draft_revision is the optimistic-concurrency
-- counter a client must echo back (a new attempt starts at 0).
ALTER TABLE assessment_attempts
    ADD COLUMN draft_answers  JSONB,
    ADD COLUMN draft_revision INTEGER     NOT NULL DEFAULT 0,
    ADD COLUMN draft_saved_at TIMESTAMPTZ,
    -- TRUE when the expiry job (not the student) submitted the attempt after its deadline.
    ADD COLUMN auto_submitted BOOLEAN     NOT NULL DEFAULT FALSE;

-- The expiry scan looks only at open attempts that have a deadline.
CREATE INDEX idx_assessment_attempts_open_deadline
    ON assessment_attempts (deadline_at)
    WHERE status = 'IN_PROGRESS' AND deadline_at IS NOT NULL;
