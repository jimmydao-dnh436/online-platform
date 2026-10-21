# CLAUDE.md

Guidance for Claude Code when working in this repository.

## Project

**LearnAnywhere** — a PWA-based online learning platform with offline access and accessibility support.
Course CO3103 (Integrated Software Engineering Project, HCMUT), Group 13. This repo is the backend;
the frontend is a separate React PWA.

- Stack: Java 25, Spring Boot 4.1.1, Maven (`./mvnw`), Spring Data JPA, Spring Security (+ OAuth2 resource server),
  Spring Modulith 2.1.1, PostgreSQL, Lombok.
- Root package: `com.project.online_platform` (main class `OnlinePlatformApplication`).
- Architecture: **modular monolith** — one deployable app, internally split into business modules.

## Working with the user

- Reply in **Vietnamese**. Code, comments, docs, commit messages and PR text are in **English**
  (the course requires English for graded documents).
- The user knows **Go well** and is **new to Spring Boot**. When introducing a Spring concept, map it to the
  closest Go idea (e.g. `OncePerRequestFilter` ~ HTTP middleware, `@RestControllerAdvice` ~ one central
  error-mapping middleware, Spring Data repository interface ~ GORM repo with the implementation generated).
- The user is building this to **learn**. Prefer explaining the next step and giving small, reviewable changes
  over generating a whole module at once. Ask before writing large amounts of code.
- Never commit or push unless asked. Never push to `main`.

## Commands

```
./mvnw spring-boot:run     # run the app (needs PostgreSQL + env vars below)
./mvnw test                # run tests
./mvnw verify              # build + tests
```

On Windows use `mvnw.cmd`. A JDK 25 is required.

Secrets come from environment variables, never from committed files: `JWT_SECRET` (Base64, >= 32 bytes),
database URL/user/password. `application.yaml` is currently minimal (only the app name); datasource and
`app.jwt.*` properties are still to be added.

## Module structure

Package by **module first, then layer**:

```
com.project.online_platform
├── pkg/                    shared infrastructure, belongs to no business module (e.g. pkg/jwtutils)
├── auth/                   Account & Access Control (the only module scaffolded so far)
│   ├── controller/  dto/  model/  repository/  service/      internal
│   └── (module root)       public contract — see rules below
├── course/                 (planned)
└── ...
```

Planned modules (from the SRS FR groups): `auth`, `course`, `learning` (enrollment and progress), `assessment`,
`interaction` (discussion and notification), `administration`, `offlinesync`.
Dependency direction is one-way, with no cycles: `auth` <- `course` <- `learning` / `assessment`
<- `interaction`, `administration`, `offlinesync`. This is a draft; revise it when the design changes.

### Rules (important)

1. **Only files at the module root are public**: `XxxApi` (interface other modules call), `XxxSummary`
   (DTOs returned across modules), and events such as `CourseApprovedEvent`. Everything in the sub-packages is internal.
2. Other modules must **never import another module's entity, repository, service implementation or controller DTO**.
   Call `XxxApi`, or listen to its events.
3. Service implementations of `XxxApi` are package-private classes under `service/`. Keep the interface public.
4. No JPA relations (`@ManyToOne` etc.) across modules. Store the other module's id (UUID) and ask its `XxxApi`.
5. Use synchronous `XxxApi` calls when you need data to decide something. Use events
   (`ApplicationEventPublisher` / `@EventListener`) when you only announce that something happened.
6. Code used by every module (JWT utilities, error model, shared config) goes in `pkg/`, not in a business module.
7. Controllers only bind/validate request data and call services. Business logic lives in `service/`.
8. Java allows one class per file, so split big services by use case (`CreateCourseService`, `ApproveCourseService`)
   instead of one giant class.

Spring Modulith treats each direct sub-package of the root package as a module, so `pkg` will be seen as one too.
Decide how to mark it as shared when the first cross-module dependency on it appears (check the Modulith docs).
TODO: add a test calling `ApplicationModules.of(OnlinePlatformApplication.class).verify()` to enforce the rules.

## API conventions

- Contract first: write `docs/api/<module>-api.md` before the code. `docs/api/auth-api.md` is the reference format
  and the source of truth for the auth module.
- Base path `/api/v1/<module>`. JSON, ISO-8601 UTC timestamps, UUID ids, emails stored in lower case.
- Errors: RFC 9457 Problem Details (`ProblemDetail`) plus a machine-readable `code` (e.g. `INVALID_CREDENTIALS`).
  Validation errors add an `errors` map. Domain code throws exceptions that carry an error code; one central
  `@RestControllerAdvice` turns them into HTTP responses. Do not build responses by hand in controllers.
- Roles: `STUDENT`, `INSTRUCTOR`, `ADMIN`. Roles map to authorities `ROLE_<name>`. Use `@PreAuthorize` for
  per-endpoint role checks and the central `SecurityFilterChain` for public vs protected paths.

## Auth module (current focus, v0.1: JWT without Redis)

Spec: `docs/api/auth-api.md`. Summary:

- Endpoints: `register`, `login`, `refresh`, `logout`, `me`. Passwords hashed with BCrypt.
- Access token: JWT HS256, 15 min, stateless. Claims: `sub` (user UUID), `email`, `roles`, `jti`, `iss`.
- Refresh token: opaque 256-bit random string, 7 days, stored as a **SHA-256 hash** in PostgreSQL, with rotation and
  reuse detection (reusing a revoked token revokes all of that user's refresh tokens).
- `ADMIN` is never creatable through the API (seed data only).
- The pom includes `spring-boot-starter-oauth2-resource-server`, so token validation is expected to go through
  Spring Security's `JwtDecoder` rather than a hand-written filter. Confirm the approach when implementing.
- Later versions (see the doc's roadmap): password reset/change (0.2), Redis for refresh tokens, `jti`
  blacklist and login rate limiting (0.3). Keep refresh-token storage behind an interface so it can move to Redis.
- Suggested build order: entities + repository -> register -> login + token issuing -> JWT validation
  and `SecurityFilterChain` -> refresh/logout -> me.

## Database

- PostgreSQL. No migration tool is configured yet. Plan: add **Flyway** (versioned SQL files in
  `src/main/resources/db/migration`, e.g. `V1__create_auth_tables.sql`).
- `spring.jpa.hibernate.ddl-auto=update` is acceptable only for throwaway local experiments, never as the real schema.
- Each module owns its own tables. Spring Modulith's JPA starter may also need its event-publication table
  once events are used.

## Git workflow

- `main` is protected and receives code only through reviewed pull requests.
- Work on branches named `feature/<module>-<topic>` (e.g. `feature/auth-register`).
- Commit messages follow Conventional Commits with the module as scope, e.g. `feat(auth): add register endpoint`,
  `chore(course): init course module structure`.
- Empty folders are not tracked by git: add a `.gitkeep` to keep a scaffolded empty package.
- Never commit secrets, `.env` files, or the `target/` directory.
