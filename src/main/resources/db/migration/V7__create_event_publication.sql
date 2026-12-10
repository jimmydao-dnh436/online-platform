-- Event publication registry of Spring Modulith (spring-modulith-starter-jpa).
-- Every event that reaches an @ApplicationModuleListener (admin AuditEventListener, interaction
-- InteractionEventListener) is stored here in the publisher's transaction and marked completed when the listener
-- returns; incomplete rows can be re-delivered. The schema is owned by Flyway (ddl-auto: none), so the table
-- must exist or the publishing transaction fails.
--
-- Mirrors the JPA entity DefaultJpaEventPublication (spring-modulith-events-jpa 2.1.1), mapped to the table
-- EVENT_PUBLICATION with Spring's snake_case column naming. TEXT is used for the three open-ended strings
-- because the JSON payload and the class name can be longer than Hibernate's default VARCHAR(255).
-- Only the default "update" completion mode is configured, so the EVENT_PUBLICATION_ARCHIVE table of the
-- "archive" mode is not created here.

CREATE TABLE event_publication (
    id                     UUID        PRIMARY KEY,
    listener_id            TEXT        NOT NULL,
    event_type             TEXT        NOT NULL,
    serialized_event       TEXT        NOT NULL,
    publication_date       TIMESTAMPTZ NOT NULL,
    completion_date        TIMESTAMPTZ,
    -- EventPublication.Status stored by name (@Enumerated STRING); no CHECK so a new library value cannot break inserts.
    status                 VARCHAR(32),
    completion_attempts    INTEGER     NOT NULL DEFAULT 0,
    last_resubmission_date TIMESTAMPTZ
);

-- Looked up by (serialized_event, listener_id) when a listener completes; a hash index because the JSON text
-- can exceed the size limit of a B-tree entry.
CREATE INDEX idx_event_publication_serialized_event ON event_publication USING HASH (serialized_event);
-- Used to find and purge completed publications.
CREATE INDEX idx_event_publication_completion_date ON event_publication (completion_date);
