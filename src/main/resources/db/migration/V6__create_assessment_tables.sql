CREATE TABLE assessments (
     id                 UUID          PRIMARY KEY,
     course_id          UUID          NOT NULL,
     lesson_id          UUID,
     title              VARCHAR(200)  NOT NULL,
     description        TEXT,
     mode               VARCHAR(20)   NOT NULL DEFAULT 'PRACTICE',
     status             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
     time_limit_minutes INTEGER,
     max_attempts       INTEGER,
     total_points       NUMERIC(6, 2) NOT NULL DEFAULT 0,
     grades_published   BOOLEAN       NOT NULL DEFAULT FALSE,
     created_by         UUID          NOT NULL REFERENCES users (id),
     created_at         TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
     updated_at         TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,

     CONSTRAINT ck_assessments_mode   CHECK (mode IN ('PRACTICE', 'GRADED')),
     CONSTRAINT ck_assessments_status CHECK (status IN ('DRAFT', 'PUBLISHED'))
);

CREATE INDEX idx_assessments_course_id ON assessments (course_id);

CREATE TABLE assessment_questions (
    id             UUID          PRIMARY KEY,
    assessment_id  UUID          NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
    question_order INTEGER       NOT NULL,
    question_type  VARCHAR(20)   NOT NULL,
    content        TEXT          NOT NULL,
    options_json   TEXT,
    correct_answer TEXT,
    explanation    TEXT,
    points         NUMERIC(6, 2) NOT NULL DEFAULT 1.00,

    CONSTRAINT ck_questions_type CHECK (question_type IN ('MULTIPLE_CHOICE', 'ESSAY'))
);

CREATE INDEX idx_assessment_questions_assessment_id ON assessment_questions (assessment_id);

CREATE TABLE assessment_attempts (
     id              UUID          PRIMARY KEY,
     assessment_id   UUID          NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
     student_id      UUID          NOT NULL REFERENCES users (id),
     status          VARCHAR(20)   NOT NULL DEFAULT 'IN_PROGRESS',
     is_offline_sync BOOLEAN       NOT NULL DEFAULT FALSE,
     score           NUMERIC(6, 2),
     started_at      TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
     submitted_at    TIMESTAMPTZ,

     CONSTRAINT ck_attempts_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED', 'GRADED'))
);

CREATE INDEX idx_assessment_attempts_assessment_student ON assessment_attempts (assessment_id, student_id);

CREATE TABLE attempt_answers (
     id                  UUID          PRIMARY KEY,
     attempt_id          UUID          NOT NULL REFERENCES assessment_attempts (id) ON DELETE CASCADE,
     question_id         UUID          NOT NULL REFERENCES assessment_questions (id),
     answer_text         TEXT,
     earned_points       NUMERIC(6, 2) NOT NULL DEFAULT 0,
     instructor_feedback TEXT,

     CONSTRAINT uq_attempt_answers_attempt_question UNIQUE (attempt_id, question_id)
);

CREATE INDEX idx_attempt_answers_attempt_id ON attempt_answers (attempt_id);