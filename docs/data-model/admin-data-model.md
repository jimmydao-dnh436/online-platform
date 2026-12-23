# Data Model — Administration Module

> **Schema status.** The tables and the SQL in section 4 match Flyway V1–V25 (`audit_entries` and `audit_entry_details` are created in V4; V19 widens the `action` and `target_type` CHECK constraints). The ERD image is an earlier snapshot: it predates V19 and the foreign keys of V4 described below.

Module: `admin` · Tables: `audit_entries`, `audit_entry_details` · Version 2026-10-31 (schema updated to V25)

Used by [administration-use-cases.md](../use-cases/administration-use-cases.md) and [API_REFERENCE.md](../api/API_REFERENCE.md). The project runs on PostgreSQL 17 (`docker-compose.yml`, CI).

The Administration module stores only the audit log. Accounts, courses, reports and enrolments are stored by the Account, Course, Interaction and Learning modules and are reached through their interfaces (`shared.contract` and the module APIs; the endpoints are in [API_REFERENCE.md](../api/API_REFERENCE.md), module admin).

## 1. ERD (Chen notation)

See the full V1–V25 ERD in [DATA_MODEL.md](../final/DATA_MODEL.md#full-entity-relationship-diagram-flyway-v1v25)

The ERD is shared with the Learning module. This module owns AUDIT_ENTRY and PERFORMS (top left); the rest is described in the Learning data model.

**Constraints and legend of the ERD** (also printed under the diagram):

| | |
|---|---|
| Constraint | Each (USER, COURSE) pair has at most one ENROLMENT. |
| Constraint | A LESSON linked to an ENROLMENT through STUDIES or LAST_STUDIED belongs to the COURSE of that ENROLMENT. |
| Constraint | ProgressPercent = ⌊100 × completed current lessons / current lessons⌋, 0 when the course has no lesson; not stored. |
| Constraint | ENROLMENT.Status = COMPLETED exactly when ENROLMENT.CompletedAt is set; STUDIES.Completed = STUDIES.CompletedAt is set. |
| Constraint | LAST_STUDIED could be derived from STUDIES (latest PositionRecordedAt); it is stored so My Courses can be sorted without reading every STUDIES row. |
| Constraint | AUDIT_ENTRY.TargetType is ACCOUNT, COURSE or REPORT and TargetId is the id of that object in its own module; an AUDIT_ENTRY is never changed or deleted. |
| Legend | Dashed rectangle, rhombus or ellipse = owned by another module (Account, Course); the Learning and Administration modules store only the id. |
| Legend | Dotted ellipse = derived attribute (calculated, not stored). Double ellipse = multivalued attribute. Underlined = key. Double line = total participation. |
| Legend | TEAM_MEMBER.Role = owner, instructor or teaching assistant; every COURSE has exactly one TEAM_MEMBER with Role = owner (its owner). |
| Legend | SECTION is called *chapter* in the use cases and the API (chapters, chapterId). |

- AUDIT_ENTRY is one action of an Administrator: who (PERFORMS), what (`Action`), on which object (`TargetType`, `TargetId`), why (`Reason`) and when (`OccurredAt`).
- `Details` is a multivalued composite attribute (double ellipse): a few (`Key`, `Value`) pairs such as `before` = `ACTIVE`, `after` = `LOCKED`.
- USER belongs to the Account module (dashed box). Every AUDIT_ENTRY has its Administrator: total participation, drawn as a double line between PERFORMS and AUDIT_ENTRY.
- The target is an account, a course or a report of another module. It is kept as two attributes, not as a relationship, because one column cannot point to three different entities.

## 2. From the ERD to the tables

Mapping follows Elmasri & Navathe, 9.1.

| ERD element | Kind | Becomes |
|---|---|---|
| AUDIT_ENTRY | entity | table `audit_entries` |
| PERFORMS (USER – AUDIT_ENTRY) | 1:N, total on AUDIT_ENTRY | `audit_entries.actor_id NOT NULL` (foreign key on the N side) |
| AUDIT_ENTRY.Details (Key, Value) | multivalued composite attribute | table `audit_entry_details`, key (`audit_entry_id`, `detail_key`) |
| AUDIT_ENTRY.TargetType, TargetId | simple attributes | `target_type`, `target_id` |
| USER | other module (Account) | no table here; referenced by id only |

Notes:

- `target_id` points to a row of another module (account, course, report or category) and has no FOREIGN KEY. `actor_id` has a real FOREIGN KEY to `users (id)` in V4 (no `ON DELETE` action, so it is `NO ACTION`); this is a cross-module foreign key that differs from the project rule (CON-10) and from the earlier version of this document.
- Every id is a UUID, like in the other modules.
- `CHECK` constraints list the eight actions and the four target types (V19; V4 had six and three). The category actions are `CATEGORY_CREATED` and `CATEGORY_VISIBILITY_CHANGED`, the new target type is `CATEGORY`.
- The application only inserts and reads these tables. It never updates or deletes an entry (BR-ADM-01, NFR-ADM-01); entries are kept at least one year. No migration or code purges them. Rows are written by `AuditLogService` (`@Transactional`) in the transaction of the moderation change.
- Neither table has a `version` or other locking column.
- The indexes follow the reads of endpoint 9: newest first, optionally one action or one target.

## 3. Tables

### audit_entries

One row per change made by an Administrator in UC-ADM-01 to UC-ADM-03 and per category action (create, switch visibility; V19), written in the same transaction as the change. `reason` holds the reason or the note typed by the Administrator, or NULL.

### audit_entry_details

Zero or more rows per entry. Keys used: `before` and `after` (status values) for accounts and courses, `commentId` for reports; the keys used for category actions are not verified (Unverified). Never a password, a token or file contents (BR-ADM-01).

## 4. Database schema

```sql
-- Administration module (UC-ADM-01..05): the audit log.
-- Mapped from the ERD (Elmasri & Navathe, 9.1). Each column says which ERD element it comes from.
-- Current state after Flyway V1..V25 (V4 created the tables, V19 replaced the two CHECK constraints).
-- actor_id has a real FOREIGN KEY to users (V4); target_id has none (several target types).

-- Entity AUDIT_ENTRY and the 1:N relationship PERFORMS (foreign key on the N side)
CREATE TABLE audit_entries (
    id          UUID         PRIMARY KEY,                     -- AUDIT_ENTRY.Id
    actor_id    UUID         NOT NULL REFERENCES users (id),  -- PERFORMS (total participation -> NOT NULL)
    action      VARCHAR(32)  NOT NULL
                CONSTRAINT audit_entries_action_check
                CHECK (action IN ('ACCOUNT_LOCKED', 'ACCOUNT_UNLOCKED',
                                  'COURSE_HIDDEN', 'COURSE_RESTORED',
                                  'REPORT_RESOLVED', 'REPORT_DISMISSED',
                                  'CATEGORY_CREATED', 'CATEGORY_VISIBILITY_CHANGED')),  -- AUDIT_ENTRY.Action
    target_type VARCHAR(16)  NOT NULL
                CONSTRAINT audit_entries_target_type_check
                CHECK (target_type IN ('ACCOUNT', 'COURSE', 'REPORT', 'CATEGORY')),     -- AUDIT_ENTRY.TargetType
    target_id   UUID         NOT NULL,                        -- AUDIT_ENTRY.TargetId (other module: no FK)
    reason      VARCHAR(500),                                 -- AUDIT_ENTRY.Reason
    occurred_at TIMESTAMPTZ  NOT NULL                         -- AUDIT_ENTRY.OccurredAt (UTC)
);
CREATE INDEX idx_audit_entries_occurred_at ON audit_entries (occurred_at DESC);
CREATE INDEX idx_audit_entries_action      ON audit_entries (action, occurred_at DESC);
CREATE INDEX idx_audit_entries_target      ON audit_entries (target_id, occurred_at DESC);

-- Multivalued composite attribute Details -> its own table
CREATE TABLE audit_entry_details (
    audit_entry_id UUID         NOT NULL REFERENCES audit_entries (id),  -- owner entry
    detail_key     VARCHAR(32)  NOT NULL,                               -- Details.Key
    detail_value   VARCHAR(500),                                        -- Details.Value
    PRIMARY KEY (audit_entry_id, detail_key)
);
```
