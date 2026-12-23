# Data Model — RBAC (Roles and Permissions)

> **Schema status.** The tables and the SQL in section 4 match Flyway V1–V25. V8 creates `roles`, `permissions` and `role_permissions` and seeds them; V16 adds one grant; V21 adds one permission and two grants; V23 deletes the permission `assessment:grades:publish` and its grant; V25 adds the permission `course:content:read` and two grants. No migration alters the table structure after V8. There is no ERD image; section 1 is a text sketch.

Module: `shared` (package `shared.security.rbac`) · Tables: `roles`, `permissions`, `role_permissions` · Version 2026-12-23 (schema updated to V25)

The tables answer one question: which role holds which permission. They are read once at startup by `RbacTablesReader`, validated against the Java enums `RoleCode` and `Permission` by `RolePermissionRegistry`, and never written by the application at run time. Changing the matrix is a new Flyway migration (INSERT or DELETE on `role_permissions`), not an endpoint change. The project runs on PostgreSQL 17 (`docker-compose.yml`, CI); this document was not checked against a running database (written from the migrations and the code, no database was run).

## 1. Relationships (text sketch)

```
roles 1 ──< N role_permissions N >── 1 permissions
```

`role_permissions` is the M:N link table with the composite key (`role_code`, `permission_code`).

There is **no table that assigns a role to a user**. Each role is derived from data that already exists:

| Role | Scope | Held by |
|---|---|---|
| `ACCOUNT` | PLATFORM | every authenticated account (implicit) |
| `ADMIN` | PLATFORM | `users.platform_role = 'ADMIN'` (the `roles` claim of the JWT) |
| `COURSE_ADMIN` | COURSE | the creator of the course (`courses.instructor_id`) |
| `INSTRUCTOR` | COURSE | a teaching assistant (a `course_team_members` row); `assessment:grade` additionally comes from the per-assistant `can_grade` flag, added by `AccessPolicy` |
| `STUDENT` | COURSE | an ACTIVE or COMPLETED enrolment |

## 2. Notes on the tables

- Codes are the primary keys (natural keys): `roles.code VARCHAR(40)`, `permissions.code VARCHAR(60)`. There are no surrogate ids, timestamps or `version` columns.
- `scope` is `PLATFORM` (applies everywhere) or `COURSE` (asked about one course), enforced by CHECK constraints.
- `role_permissions` has real foreign keys to both parent tables (no `ON DELETE` action, so `NO ACTION`). They sit inside the same module, as the project rule requires.
- Migrations are additive except V23: V16 and V21 insert rows and leave V8 untouched; V23 deletes the grant first and then the permission row (the foreign key `fk_role_permissions_permission` forbids the reverse order). V16 uses `ON CONFLICT (role_code, permission_code) DO NOTHING`; V21 inserts without `ON CONFLICT`.
- The application has no repository or entity for these tables; `RbacTablesReader` runs three plain `SELECT`s through `JdbcTemplate`. Nothing writes the tables except Flyway.

## 3. Tables

### roles

Five rows (seed V8): `ACCOUNT`, `ADMIN` (PLATFORM) and `COURSE_ADMIN`, `INSTRUCTOR`, `STUDENT` (COURSE). The set must equal the enum `RoleCode`. `COURSE_ADMIN` is deliberately not called `ADMIN`: `ADMIN` is the platform administrator, `COURSE_ADMIN` owns one course.

### permissions

Seventeen rows: fifteen from V8 (the sixteenth V8 permission, `assessment:grades:publish`, was deleted by V23), `discussion:moderate` from V21 and `course:content:read` from V25. The set must equal the enum `Permission`. For PLATFORM permissions the code is also the authority name given to Spring Security, so `@PreAuthorize("hasAuthority('category:manage')")` works.

| Code | Scope | Added in |
|---|---|---|
| `course:create` | PLATFORM | V8 |
| `enrolment:self` | PLATFORM | V8 |
| `category:manage` | PLATFORM | V8 |
| `course:moderate` | PLATFORM | V8 |
| `course:update` | COURSE | V8 |
| `course:content:update` | COURSE | V8 |
| `course:visibility` | COURSE | V8 |
| `course:team:manage` | COURSE | V8 |
| `course:learners:read` | COURSE | V8 |
| `learning:study` | COURSE | V8 |
| `assessment:create` | COURSE | V8 |
| `assessment:update` | COURSE | V8 |
| `assessment:publish` | COURSE | V8 |
| `assessment:grade` | COURSE | V8 |
| `assessment:take` | COURSE | V8 |
| `discussion:moderate` | COURSE | V21 |
| `course:content:read` | COURSE | V25 |

### role_permissions

Seed matrix after V8, V16, V21, V23 and V25: 20 rows (15 from V8, 1 from V16, 2 from V21, 2 from V25).

| Role | Permission | Source |
|---|---|---|
| `ACCOUNT` | `course:create` | V8 |
| `ACCOUNT` | `enrolment:self` | V8 |
| `ADMIN` | `category:manage` | V8 |
| `ADMIN` | `course:moderate` | V8 |
| `COURSE_ADMIN` | `course:update` | V8 |
| `COURSE_ADMIN` | `course:content:update` | V8 |
| `COURSE_ADMIN` | `course:visibility` | V8 |
| `COURSE_ADMIN` | `course:team:manage` | V8 |
| `COURSE_ADMIN` | `course:learners:read` | V8 |
| `COURSE_ADMIN` | `assessment:create` | V8 |
| `COURSE_ADMIN` | `assessment:update` | V8 |
| `COURSE_ADMIN` | `assessment:publish` | V8 |
| `COURSE_ADMIN` | `assessment:grade` | V8 |
| `COURSE_ADMIN` | `discussion:moderate` | V21 |
| `COURSE_ADMIN` | `course:content:read` | V25 |
| `INSTRUCTOR` | `course:learners:read` | V16 |
| `INSTRUCTOR` | `discussion:moderate` | V21 |
| `INSTRUCTOR` | `course:content:read` | V25 |
| `STUDENT` | `learning:study` | V8 |
| `STUDENT` | `assessment:take` | V8 |

The V8 rows that remain are 2 (ACCOUNT) + 2 (ADMIN) + 9 (COURSE_ADMIN) + 2 (STUDENT) = 15 (V8 seeded 10 for COURSE_ADMIN; V23 removed `assessment:grades:publish`).

Per role, the effective grants in the table:

| Role | Permissions held in `role_permissions` |
|---|---|
| `ACCOUNT` | `course:create`, `enrolment:self` |
| `ADMIN` | `category:manage`, `course:moderate` |
| `COURSE_ADMIN` | `course:update`, `course:content:update`, `course:visibility`, `course:team:manage`, `course:learners:read`, `assessment:create`, `assessment:update`, `assessment:publish`, `assessment:grade`, `discussion:moderate`, `course:content:read` |
| `INSTRUCTOR` | `course:learners:read`, `discussion:moderate`, `course:content:read` (plus `assessment:grade` per assistant through `can_grade`, not a row) |
| `STUDENT` | `learning:study`, `assessment:take` |

Design decisions recorded in the migrations: `INSTRUCTOR` has no `course:update` because `CourseApi.canManageCourse` is backed by it and also drives announcements and deadline reminders, so those stay owner-only; V21 added `discussion:moderate` so assistants can moderate comments without `course:update`; V25 added `course:content:read` so assistants can read the outline and lessons while writing stays with `course:content:update` (owner only).

## 4. Database schema

```sql
-- RBAC core. Current state after Flyway V1..V25 (V8 structure and seed, V16, V21 and V25 add grants, V23 removes one permission).

CREATE TABLE roles (
    code  VARCHAR(40) PRIMARY KEY,
    scope VARCHAR(10) NOT NULL,
    CONSTRAINT ck_roles_scope CHECK (scope IN ('PLATFORM', 'COURSE'))
);

CREATE TABLE permissions (
    code  VARCHAR(60) PRIMARY KEY,
    scope VARCHAR(10) NOT NULL,
    CONSTRAINT ck_permissions_scope CHECK (scope IN ('PLATFORM', 'COURSE'))
);

CREATE TABLE role_permissions (
    role_code       VARCHAR(40) NOT NULL,
    permission_code VARCHAR(60) NOT NULL,
    CONSTRAINT pk_role_permissions PRIMARY KEY (role_code, permission_code),
    CONSTRAINT fk_role_permissions_role       FOREIGN KEY (role_code)       REFERENCES roles (code),
    CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_code) REFERENCES permissions (code)
);
-- No secondary indexes: the tables hold a few dozen rows and are read whole at startup.
-- Seed rows: see section 3 (V8, V16, V21, V23, V25).
```

## 5. Startup consistency check

`RbacConfiguration` creates the bean `RolePermissionRegistry` eagerly: `RolePermissionRegistry.fromTables(new RbacTablesReader(jdbc).read())`. Spring Boot makes the `JdbcTemplate` wait for Flyway, so the check always sees the migrated tables. Any disagreement throws `RbacConfigurationException` listing every problem, and the application does not start (Go equivalent: `main` panics on an invalid config before `ListenAndServe`).

The check runs in both directions:

| Check | Failure message pattern |
|---|---|
| Every row of `roles` has a `RoleCode` constant | table roles has 'X' but enum RoleCode has no such constant |
| Every `RoleCode` constant has a row, with the same scope | enum RoleCode.X has no row in table roles / scope mismatch |
| Every row of `permissions` has a `Permission` constant | table permissions has 'X' but enum Permission has no such constant |
| Every `Permission` constant has a row, with the same scope | enum Permission.X has no row in table permissions / scope mismatch |
| Each `role_permissions` row names a known role and permission | row names a role or permission unknown to the enum |
| A role is granted only permissions of its own scope | grants a COURSE permission to a PLATFORM role (or the reverse) |

The matrix itself (which role holds which permission) is data and is not compared with a fixed list. After validation every role has an entry in the registry, also `INSTRUCTOR` without grants, so a lookup never returns null.

Consequence for migrations: adding a permission needs the INSERT in a new migration and a new `Permission` constant in the same change; either alone stops the application at startup.

## 6. Invariants and cross-module rules

- Role-to-user assignment is not stored (see section 1); the sources are `users.platform_role` (User module), `courses.instructor_id` and `course_team_members` (Course module), `enrolments.status` (Learning module). Callers name a `Permission` and never a role.
- Ownership of a record (for example "this attempt belongs to this user") is not a permission and stays a rule in the owning service.
- The tables are static at run time; caches are not needed. A running instance does not see a matrix change until it restarts.
- Unverified: the deployment-time behaviour when a migration adds a grant on a database where rows were inserted by hand (V16 tolerates it with `ON CONFLICT DO NOTHING`; V21 would fail on a duplicate key).
