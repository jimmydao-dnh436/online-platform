# Data Model — Accessibility Module

> **Schema status.** The table and the SQL in section 4 match Flyway V1–V25. `user_preferences` is created in V5 and no later migration changes it. There is no ERD image; section 1 is a text sketch.

Module: `accessibility` · Tables: `user_preferences` · Version 2026-12-12 (schema updated to V25)

The module stores one display-preference record per user: font scale, theme and high contrast. The project runs on PostgreSQL 17 (`docker-compose.yml`, CI); this document was not checked against a running database (written from the migration and the code, no database was run).

Not to be confused with `notification_preferences` (V21), which belongs to the Interaction module.

## 1. Relationships (text sketch)

```
users 1 ──0..1 user_preferences    (user_preferences.user_id is the PK and a FK to users.id, ON DELETE CASCADE)
```

A user without a row has the defaults; a row exists only after the first write.

## 2. Notes on the table

- `user_id` is both primary key and foreign key, so there is at most one row per user. The foreign key to `users (id)` crosses a module boundary (accessibility -> user) and has `ON DELETE CASCADE`; the JPA entity holds `userId` as a plain UUID column with no association. This differs from the project rule of no cross-module foreign keys (CON-10); `notification_preferences` (V21) was created without one.
- Defaults live in two places that must agree: the SQL defaults (`font_scale` 100, `theme` `'LIGHT'`, `high_contrast` FALSE, `revision` 1) and `PreferenceResponse` (100, `LIGHT`, false) returned when no row exists, with `revision` 0 and `updatedAt` null.
- Allowed values: `font_scale` 80–150 (CHECK, mirrored by `@Min(80) @Max(150)` on the request); `theme` is `LIGHT` or `DARK` (CHECK; enum `ThemeMode` stored by name).

## 3. Tables

### user_preferences

One row per user who changed a preference.

- **Reads.** `PreferenceService.getPreferences` returns the row, or the defaults when there is none. Reading never inserts.
- **Upsert, no locking read.** Writes are native `INSERT ... ON CONFLICT (user_id) DO UPDATE` (`UserPreferenceRepository.upsert`): the first write inserts with `revision = 1`; later writes overwrite the three display columns, set `revision = revision + 1` and `updated_at = CURRENT_TIMESTAMP`, in one statement. Two concurrent first writes cannot violate the primary key.
- **Revision column.** `revision` (`INTEGER NOT NULL DEFAULT 1`) is a counter, not a JPA `@Version`; the entity maps it as a plain field. It is incremented on every write (including a write that changes nothing).
- **Optimistic check.** When the request carries `expectedRevision`, `upsertIfRevision` applies the write only if the stored revision equals it (0 means "no row yet"), in one statement, so two devices cannot both pass the check; PostgreSQL re-evaluates the `WHERE` on the latest committed row after waiting for a concurrent writer. Returns 0 rows when the revision differs, and `PreferenceService` answers 409 `PREFERENCES_REVISION_CONFLICT` with `currentRevision` (0 when nothing is stored). Without `expectedRevision` the write overwrites (last write wins), so older clients keep working.
- **Reset.** `resetPreferences` is an upsert of the defaults; the row is kept and `revision` still increases. It does not delete the row.
- `updated_at` is set by the SQL statements (`CURRENT_TIMESTAMP`) and also annotated `@UpdateTimestamp` on the entity; the entity is not used for writes in the code read here.
- Written by: `PreferenceService` only (`updatePreferences`, `resetPreferences`), each in a `@Transactional` method. Read by the same service.

## 4. Database schema

```sql
-- Accessibility module: display preferences of a user.
-- Current state after Flyway V1..V25 (V5 created the table; later migrations do not change it).

CREATE TABLE user_preferences (
    user_id       UUID        PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    font_scale    INTEGER     NOT NULL DEFAULT 100,
    theme         VARCHAR(10) NOT NULL DEFAULT 'LIGHT',
    high_contrast BOOLEAN     NOT NULL DEFAULT FALSE,
    revision      INTEGER     NOT NULL DEFAULT 1,            -- write counter for the optimistic check
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_user_preferences_font_scale CHECK (font_scale BETWEEN 80 AND 150),
    CONSTRAINT ck_user_preferences_theme      CHECK (theme IN ('LIGHT', 'DARK'))
);
-- No secondary index: every access is by the primary key.
```

## 5. Invariants and cross-module rules

- At most one row per user; the revision of an existing row is always at least 1.
- Only the accessibility module writes this table. Other modules do not read it.
- Deleting a `users` row removes its preferences (`ON DELETE CASCADE`); a soft delete (`users.deleted_at`) does not, so the row remains while the account is soft-deleted.
- Unverified: whether the PWA uses `revision` for offline conflict handling beyond the 409 response (client behaviour is outside this repository's schema).
