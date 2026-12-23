<a id="readme-top"></a>

# LearnAnywhere

[![CI](https://github.com/jimmydao-dnh436/online-platform/actions/workflows/ci.yaml/badge.svg)](https://github.com/jimmydao-dnh436/online-platform/actions/workflows/ci.yaml)

Online learning platform with offline practice: a Spring Boot API, a React PWA and PostgreSQL.

LearnAnywhere lets learners find and study courses, lets course owners author and publish content, and lets administrators keep the catalogue safe. It is a team project of Group 13 for the course CO3103 at Ho Chi Minh City University of Technology (HCMUT).

## Table of contents

- [Background](#background)
- [Screenshots](#screenshots)
- [Features](#features)
- [Built with](#built-with)
- [Architecture](#architecture)
- [Install](#install)
- [Usage](#usage)
- [Testing](#testing)
- [Continuous integration](#continuous-integration)
- [Project structure](#project-structure)
- [Documentation](#documentation)
- [Known limitations](#known-limitations)
- [Security](#security)
- [Maintainers](#maintainers)
- [Acknowledgments](#acknowledgments)
- [Contributing](#contributing)
- [License](#license)

## Background

Many learners study on unreliable connections and with different accessibility needs. The project explores a platform where a lesson can be opened again where the learner stopped, practice assessments can be answered without a connection and synced later, and display preferences follow the account. The backend is a modular monolith so the modules can be developed by separate people and still be deployed as one service.

## Screenshots

| Lesson player | Assessment attempt |
|---|---|
| ![Lesson player with course outline and offline download](docs/images/lesson-player.jpg) | ![Practice assessment with autosaved multiple-choice answers](docs/images/assessment-attempt.jpg) |
| **Essay grading** | **Teaching assistant view** |
| ![Grading screen with the learner answer, points and feedback](docs/images/grading.jpg) | ![Read-only course content with a grading tab](docs/images/assistant-course.jpg) |

The screenshots use the fictional accounts of the [sample data](scripts/seed-demo/README.md).

## Features

- **Catalogue:** public course search by category and level, and course detail pages.
- **Authoring:** courses, sections and lessons (video, text, document and slide links), a DRAFT to PUBLISHED lifecycle, and a course team of teaching assistants who can read the course content and, with a per-person permission, grade. Any active account becomes the owner of a course by creating it; `ADMIN` is a separate platform role.
- **Learning:** enrolment, a lesson player, saved position, completion, progress and resume.
- **Assessments:** PRACTICE and GRADED modes, multiple-choice questions scored automatically, essays graded by hand, answer autosave, time limits with a short grace period, and automatic closing of expired attempts. A learner sees the score as soon as the attempt is submitted and finds past attempts under **My results**; the correct answers of a GRADED assessment stay hidden.
- **Offline:** an installable PWA shell; practice assessments can be saved on the device, answered offline and synced later without being counted twice.
- **Teaching:** course owners add assistants by email or username; assistants get a read-only view of the course and, if permitted, a grading queue.
- **Interaction:** lesson discussion with content reports, course announcements, deadline reminders and in-app notifications.
- **Accessibility:** per-account display preferences.
- **Administration:** moderation of users, courses and categories, report resolution, a dashboard and an audit log.

## Built with

| Layer | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4.1.2, Spring Modulith 2.1.1, Spring Security (JWT), Spring Data JPA, Flyway, Maven wrapper |
| Database | PostgreSQL 17 |
| Frontend | React 19, TypeScript, Vite 8, Tailwind CSS 4, React Router 7 |
| Testing | JUnit 5, Spring MVC tests, PostgreSQL integration tests, Playwright |
| Delivery | GitHub Actions, Dockerfiles, Docker Compose |

## Architecture

The backend is a **modular monolith**: one deployable Spring Boot process whose modules are Java packages under `com.project.online_platform`. Module boundaries are verified by `ModularityTests`. A module calls another one through a small public API that passes IDs, never JPA entities, or announces a completed action with a Spring Modulith event.

| Module | Responsibility |
|---|---|
| `user` | registration, login, token lifecycle, profile, password reset, account status |
| `course` | categories, catalogue, authoring, sections, lessons, course team, publication |
| `learning` | enrolment, study progress, resume, offline operation receipts |
| `assessment` | assessments, questions, attempts, grading, results |
| `offline` | practice packages and offline practice result sync |
| `interaction` | discussion, reports, announcements, notifications, deadline reminders |
| `admin` | moderation, report resolution, dashboard, audit log |
| `accessibility` | per-account preferences |
| `shared` | cross-cutting HTTP, security (JWT, rate limiting) and error handling; shared contracts and role-based access control |

The API has 93 endpoints under `/api/v1`, returns JSON, uses UUID identifiers and reports errors as Problem Details with a machine-readable `code`. See the [architecture and API inventory](docs/final/ARCHITECTURE_AND_API.md) and the [API reference](docs/api/API_REFERENCE.md).

## Install

### Dependencies

- JDK 25
- Node.js supported by Vite 8, and npm
- PostgreSQL 17, or Docker to run the `db` service of `docker-compose.yml`

### Backend

1. Clone the repository and copy the environment template.

   ```powershell
   git clone https://github.com/jimmydao-dnh436/online-platform.git
   cd online-platform
   Copy-Item .env.example .env
   ```

2. Edit `.env`. The backend reads it from the repository root, and Git ignores it; never commit real credentials.

   | Variable | Used by | Meaning |
   |---|---|---|
   | `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | backend | JDBC URL, user and password of the database |
   | `DB_NAME`, `DB_USER` | Docker Compose | database and user created by the `db` service; keep them consistent with `DB_URL` and `DB_USERNAME` |
   | `JWT_SECRET` | backend | Base64 secret of at least 32 random bytes, for example from `openssl rand -base64 48` |
   | `CORS_ALLOWED_ORIGINS` | backend | exact browser origin(s) of the frontend, comma separated |
   | `ADMIN_EMAIL`, `ADMIN_USERNAME`, `ADMIN_PASSWORD` | backend | optional first administrator, created at startup only when all three are set |
   | `SPRINGDOC_ENABLED` | backend | set to `true` only in a trusted environment to expose Swagger UI |
   | `VITE_API_BASE_URL` | frontend build | public API URL, for example `http://localhost:8080/api/v1` |

3. Start PostgreSQL if you do not have one, then run the backend. Flyway applies migrations `V1` to `V25` on startup, and Hibernate schema generation is disabled.

   ```powershell
   docker compose up -d db
   .\mvnw.cmd spring-boot:run
   ```

   On macOS or Linux use `./mvnw spring-boot:run`. The API listens on port 8080.

### Frontend

```powershell
cd frontend
npm ci
Copy-Item .env.example .env.local
npm run dev
```

Open `http://localhost:5173`. Docker deployment and production notes are in the [installation guide](docs/final/INSTALL_AND_DEMO.md).

## Usage

- Register at `/auth/register` and sign in. Creating a course makes you its owner: add sections and lessons, then publish it. Another account can enrol, study, save its position and take assessments.
- The first administrator comes from the optional `ADMIN_*` variables. It can moderate users, courses, categories and reports.
- Demo content (three categories, three courses, four assessments and two sample accounts) is created through the public API, never by direct SQL. It needs an existing administrator and passwords you supply in environment variables; the exact steps are in [`scripts/seed-demo/README.md`](scripts/seed-demo/README.md). Run it only against a disposable database, and keep the passwords out of Git.

  ```powershell
  # Check the plan without sending any request, then load the sample data.
  node scripts/seed-demo/seed.mjs --check
  node scripts/seed-demo/seed.mjs
  ```

- A suggested walk-through of the main flows is in the [installation guide](docs/final/INSTALL_AND_DEMO.md#presentation-walk-through).

## Testing

```powershell
# Backend. The PostgreSQL integration tests need DB_URL, DB_USERNAME, DB_PASSWORD and JWT_SECRET
# in the environment and are skipped when DB_URL is absent. Use a disposable database.
.\mvnw.cmd verify

# Frontend
cd frontend
npm run lint
npm run build
npm run test:ui     # assessment, offline-session, community and teaching screens against a mocked API
npm run test:pwa    # offline shell; run npm run build first
```

The end-to-end specs `01-happy-path`, `02-authz-negative`, `03-offline-sync` and `04-a11y-responsive` in `frontend/e2e` need a running backend, a throwaway administrator (`ADMIN_USERNAME`, `ADMIN_PASSWORD`) and Chromium. They write data, so never aim them at a database you care about. Sign-in is rate limited, so wait about a minute between runs. Results and limits are in the [test report](docs/qa/TEST_REPORT.md); the planned cases are in [TEST_CASES](docs/qa/TEST_CASES.md).

## Continuous integration

`.github/workflows/ci.yaml` runs `./mvnw verify` against a PostgreSQL 17 service on pull requests into `main`, on pushes to `main` and on version tags (`v*.*.*`). It does not yet build or lint the frontend, run the end-to-end specs, build Docker images or deploy.

## Project structure

```text
online-platform/
├── src/main/java/com/project/online_platform/   backend modules
├── src/main/resources/db/migration/             Flyway migrations (append-only)
├── src/test/                                    unit and PostgreSQL integration tests
├── frontend/                                    React app (src, e2e specs, public PWA files)
├── scripts/seed-demo/                           demo data through the public API
├── docs/                                        PRD, API reference, data model, use cases, QA, final report
├── Dockerfile, docker-compose*.yml, .env.example
└── .github/workflows/ci.yaml
```

## Documentation

| Document | Content |
|---|---|
| [Product requirements](docs/PRD.md) | scope and requirements |
| [Architecture and API inventory](docs/final/ARCHITECTURE_AND_API.md) | modules, routes, events |
| [API reference](docs/api/API_REFERENCE.md) | every endpoint, access rule and error code |
| [Data model](docs/final/DATA_MODEL.md) | tables and relationships |
| [Installation and reproduction](docs/final/INSTALL_AND_DEMO.md) | local and Docker setup |
| [Test report](docs/qa/TEST_REPORT.md), [known issues](docs/qa/KNOWN_ISSUES.md) | verification results and open limits |
| [Final report draft](docs/final/FINAL_REPORT.md), [advanced evaluation](docs/final/ADVANCED_EVALUATION.md) | course submission material |

## Known limitations

- An administrator restore publishes a course even if its owner had hidden it before the administrator did.
- Discussion comments show no author names.
- A learner who has left a course still sees old attempts in their attempt list, but cannot open the results.
- No file storage: lesson media and thumbnails are referenced by `http` or `https` URL, and there is no upload endpoint.
- Email sending is a stub; there is no SMTP integration.
- The rate limiter keeps its counters in memory, so it protects a single instance only.
- A GRADED assessment can be retaken several times, and the per-question points a student sees can reveal which multiple-choice answer was right, even though the correct answer itself is hidden. This is accepted, because repeated attempts are meant for revision.
- Videos have no captions or transcripts, and no screen-reader or WCAG audit has been done.
- Multiple-choice questions have a single correct answer, and assessments have no pass mark.
- Adding a teaching assistant by email reveals the display name of that account, and the endpoint is not rate limited.
- The Docker images are provided but have not been built and run end to end.
- The full list is in [known issues](docs/qa/KNOWN_ISSUES.md).

## Security

Keep secrets in environment variables or in an ignored `.env`, never in the repository. Use a new random `JWT_SECRET` for every environment. Swagger UI is off unless `SPRINGDOC_ENABLED=true`.

## Maintainers

[jimmydao-dnh436](https://github.com/jimmydao-dnh436) maintains this repository. All contributors are listed on the [contributors graph](https://github.com/jimmydao-dnh436/online-platform/graphs/contributors).

## Acknowledgments

- Layout adapted from the [standard-readme](https://github.com/RichardLitt/standard-readme) specification and [Best-README-Template](https://github.com/othneildrew/Best-README-Template).
- [Spring Boot](https://docs.spring.io/spring-boot/), [Spring Modulith](https://docs.spring.io/spring-modulith/reference/), [React](https://react.dev/), [Vite](https://vite.dev/) and [Playwright](https://playwright.dev/).

## Contributing

Questions and bug reports go to the repository's issue tracker. Changes are welcome as pull requests that a maintainer reviews before merge.

1. Create a task branch from `main`; never push directly to `main`.
2. Write commit messages as [Conventional Commits](https://www.conventionalcommits.org/).
3. Add a new Flyway migration instead of editing one that was already applied.
4. Run the targeted tests, then `./mvnw verify`, before you open a pull request.

## License

No license has been chosen yet, so all rights are reserved by the authors and the code may not be reused without their permission. The team will add a `LICENSE` file once the decision is made.
