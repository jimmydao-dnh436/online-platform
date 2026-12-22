# English live-demo script and slide outline

**Draft for the current source.** The browser now has assessment pages, an offline practice page and a PWA shell. Do not promise offline lesson playback, install-prompt behavior or any interaction UI (discussion, notifications) that has not been rehearsed on the final deployment. Replace the timing and account references with the team's actual rehearsal data.

## Slides (suggested 6–8 minutes; adjust to the announced limit)

1. **Problem and users:** a learner needs to find, study and resume a course; an owner needs to publish it; ADMIN keeps the catalogue and interactions safe.
2. **Requirements trace:** show three persona flows and the chosen Hướng 7 objective. Distinguish implemented backend, browser integration and measured evidence (91 endpoints, [API reference](../api/API_REFERENCE.md)).
3. **Architecture:** use the [current architecture map](ARCHITECTURE_AND_API.md); explain one Spring Boot process, React browser, PostgreSQL/Flyway, direct module APIs and after-commit events.
4. **Data and decisions:** categories PUBLIC/PRIVATE, owner/course-team permissions, published-content lock, optimistic version, offline receipt semantics.
5. **Verification:** show the [current test report](../qa/TEST_REPORT.md), including skipped DB tests or any DB-backed failures. Quote the latest backend figure (21 December 2026, `./mvnw verify`: 1,255 tests, 0 failures/errors/skips) and the 12 December 2026 figures: 1,244 backend tests with 0 failures/errors/skips on a throwaway PostgreSQL 17 database; Playwright core 11 passed, assessment UI 3 passed, PWA shell 1 passed; eslint, tsc and vite build clean. Add the exact source revision.
6. **Advanced direction:** show the [evaluation table](ADVANCED_EVALUATION.md). The offline practice and PWA-shell checks passed with a mocked API or production build; say so, and state that a real-backend offline lesson run is not recorded.
7. **Limits and reflection:** report the actual deployment, missing features, trade-offs and contributions, with issue/PR/commit links from the team's weekly log.

## Live walk-through (routes from `frontend/src/router.tsx`)

Seeded data (from `scripts/seed-demo/README.md`, only if the seed was run on a disposable database): courses searchable by "SQL", "HTTP" and "Accessible"; owner `taylor.nguyen`; learner `jordan.lee` enrolled in all three courses; the SQL course has a GRADED assessment (multiple-choice plus essay) and the other assessments are PRACTICE. Passwords are handed over separately and must not appear on slides.

| Step | Speaker action | Expected observation / fallback |
|---|---|---|
| 1 | Open `/courses` as a guest, search (for example "SQL") and open a course at `/courses/:slug`. | Published catalogue/detail, no authoring controls for guests. If data is absent, run the seed or create a PUBLIC category and course first. |
| 2 | Log in at `/auth/login` as the owner, open `/instructor`, then `/instructor/courses/:id`; show sections, lessons and publication. Optionally open `/instructor/courses/:courseId/assessments` and an assessment at `/instructor/assessments/:assessmentId`. | Course editor and assessment authoring. Refresh the editor version before another metadata/visibility update. |
| 3 | Log in as the learner, open `/learn`, then `/learn/:courseId`; save a position, complete a lesson, show progress and resume. | Progress persists across a reload. |
| 4 | Open `/learn/:courseId/assessments`, start an assessment, submit, and view `/attempts/:attemptId/result`. As the owner, grade an essay at `/instructor/attempts/:attemptId/grade`. | MULTIPLE_CHOICE is scored automatically; a GRADED result shows its score as soon as it is submitted (keys stay hidden; an essay attempt shows the partial score until graded). |
| 5 | Offline: on the assessment list use "Save practice offline" (and "Save text lessons offline" in the player), switch the browser offline, open `/offline/practice/:assessmentId`, answer, reconnect. | The result syncs after reconnection (`04-assessment-ui.spec.ts` covers this with a mocked API). Use a production build (`npm run build`, `npm run preview`) for the app-shell reload. External media needs a connection. |
| 6 | Open `/account` and change the display/accessibility settings. | Settings are applied after save and stored per account. |
| 7 | Log in as ADMIN; open `/admin/categories`, `/admin/courses`, `/admin/users`, `/admin/reports` and `/admin/audit-log`. | Category PUBLIC/PRIVATE and a real moderation action only with prepared non-sensitive data. |

Do not demonstrate discussion, announcements, deadline reminders or notifications in the browser: no UI exists for them. They can be shown only through a sanitized API client.

## Rehearsal checklist

- Record the exact release commit, deployment URL, browser version and three disposable demo accounts in the secure handover package.
- Verify guest, owner, learner and ADMIN screens from a clean browser session and an external network.
- Prepare one published course with text/video material, a separate learner enrolment, a category and one safe report. Avoid real personal data.
- Keep a backup video if the team produces one; the brief recommends it but does not require it.
- Use English UI labels, slides and narration consistently, as required by the brief.
