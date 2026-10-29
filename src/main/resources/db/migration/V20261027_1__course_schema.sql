-- Course module schema (UC-CRS-01..07, FR-CRS-01..13).
DROP TABLE IF EXISTS lessons CASCADE;
DROP TABLE IF EXISTS sections CASCADE;
DROP TABLE IF EXISTS courses CASCADE;
DROP TABLE IF EXISTS categories CASCADE;

CREATE TABLE categories (
    id          UUID         PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    status      VARCHAR(20),
    slug        VARCHAR(200) NOT NULL,
    CONSTRAINT uk_categories_slug UNIQUE (slug)
);

CREATE TABLE courses (
    id             UUID           PRIMARY KEY,
    category_id    UUID           NOT NULL,
    instructor_id  UUID           NOT NULL,
    title          VARCHAR(200)   NOT NULL,
    slug           VARCHAR(200)   NOT NULL,
    description    TEXT,
    requirements   TEXT,
    thumbnail_url  VARCHAR(500),
    price          NUMERIC(12, 2) NOT NULL DEFAULT 0,
    status         VARCHAR(20)    NOT NULL DEFAULT 'DRAFT',
    created_at     TIMESTAMP(6)   NOT NULL,
    updated_at     TIMESTAMP(6)   NOT NULL,
    published_at   TIMESTAMP(6),
    rejected_at    TIMESTAMP(6),
    CONSTRAINT uk_courses_slug UNIQUE (slug),
    CONSTRAINT fk_courses_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
CREATE INDEX idx_courses_instructor ON courses (instructor_id);
CREATE INDEX idx_courses_status ON courses (status);

CREATE TABLE sections (
    id          UUID         PRIMARY KEY,
    course_id   UUID         NOT NULL,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    position    INTEGER      NOT NULL,
    CONSTRAINT uk_sections_course_position UNIQUE (course_id, position),
    CONSTRAINT fk_sections_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE CASCADE
);
CREATE INDEX idx_sections_course ON sections (course_id);

CREATE TABLE lessons (
    id               UUID         PRIMARY KEY,
    id_section       UUID         NOT NULL,
    title            VARCHAR(200) NOT NULL,
    description      TEXT,
    content_type     VARCHAR(20)  NOT NULL,
    content_url      VARCHAR(500),
    content          TEXT,
    duration_seconds INTEGER,
    position         INTEGER      NOT NULL,
    CONSTRAINT uk_lessons_section_position UNIQUE (id_section, position),
    CONSTRAINT fk_lessons_section FOREIGN KEY (id_section) REFERENCES sections (id) ON DELETE CASCADE
);
CREATE INDEX idx_lessons_section ON lessons (id_section);
