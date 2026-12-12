# Review notes and open issues — `feat/fix-backend`

**Checked:** 12 December 2026 against the current source tree. This is a review queue, not a list of confirmed production incidents. Documentation-only update.

| ID | Area | Evidence and impact | Recommended review |
|---|---|---|---|
| KI-FINAL-01 | Frontend Assessment | Learner and instructor routes now cover online assessment authoring, attempts, grading and results. A mocked browser flow is included; a full browser run against a disposable backend is still needed. | Verify authoring, attempt, grade and release against a clean seeded database. |
| KI-FINAL-02 | Hướng 7 PWA/offline | The frontend now has a manifest, service worker, TEXT lesson cache, progress queue and offline PRACTICE flow. External media needs a connection; measured end-to-end offline browser evidence is pending. | Run install/cache/offline PRACTICE/reconnect against a clean seeded database and measure it using `docs/final/ADVANCED_EVALUATION.md`. |
| KI-FINAL-03 | Test isolation | A DB run overlapping compilation failed to load a class. Reusing that DB produced two assertion failures; a new database and full run passed all 1,047 tests. This did not establish an API defect. | Run CI against a newly provisioned DB and avoid concurrent builds in one `target`; investigate whether tests are safe on a reused database. |
| KI-FINAL-04 | Frontend CI | `.github/workflows/ci.yaml` runs Maven verification only. A passing CI run cannot establish that the React bundle or lint works. | Add `npm ci`, build and lint to CI, with browser E2E as a separately managed integration stage. |
| KI-FINAL-05 | Deployment configuration | `npm run build` passes with a warning when `VITE_API_BASE_URL` is unset; deployed bundle then calls localhost. Docker Compose has a build arg, but external URL/TLS/access were not checked. | Set public API URL and CORS per environment; verify from a browser outside the host. |
| KI-FINAL-06 | Documentation drift | Older API/use-case/QA files describe earlier behavior, e.g. blanket public `/courses/**`, ADMIN DRAFT-to-HIDDEN, old offline receipt semantics, and prior test totals. | Use the current inventory and controller/DTO source; update remaining detailed examples before handover. |
| KI-FINAL-07 | Demo data | Optional admin seeding exists, but no verified one-command dataset for learner, owner and administrator workflows was found. | Prepare test-only seeded content and secure account handover; confirm all three role flows. |
| KI-FINAL-08 | Rate limiting | Open. `KeyedRateLimiter` keeps buckets in an in-memory `ConcurrentHashMap`, so limits are per instance and reset on restart. With several instances the effective limit multiplies. | Acceptable for one instance; move to a shared store (for example Redis or a gateway) before scaling out. |
| KI-FINAL-09 | Email delivery | Open. `PasswordResetEmailSender.deliver` only logs (never the token) and the notification email is a logging stub (`LoggingEmailNotifier`). No real SMTP adapter exists, so no mail is sent. | Add an SMTP/provider adapter; until then reset tokens cannot reach users outside a demo. |
| KI-FINAL-10 | Media storage | Open. Lesson media is referenced only by http/https URL (`shared.web.HttpUrls`); no file upload and no MinIO/S3 storage exist. | Host files externally and paste URLs; add object storage if uploads are required. |
| KI-FINAL-11 | Assessment grades | Open. `publishGrades` checks permission and ungraded SUBMITTED attempts only; it does not check assessment mode or status. `gradeEssayQuestions` (PUT grade) has no `gradesPublished` guard, so a published grade can still be changed. | Decide intended rules (reject non-GRADED/non-PUBLISHED, freeze grades after publication) and add tests. |
| KI-FINAL-12 | Attempt expiry | Open. `AttemptExpiryService` skips GRADED assessments whose grades are published, so overdue IN_PROGRESS attempts stay open (submit is refused with `GRADES_ALREADY_PUBLISHED`). | Harmless to scores; consider closing such attempts unscored. |
| KI-FINAL-13 | Assessment authoring | Open. PATCH treats `null` as "unchanged" for `maxAttempts` and `timeLimitMinutes`, so they cannot be reset to unlimited. Deleting a question keeps remaining `questionOrder` values (gaps allowed by design). | Recreate the assessment, or add an explicit "unlimited" value; gaps only matter if a client assumes contiguous numbers. |
| KI-FINAL-14 | Audit log | Open. `AuditEventListener` (`@ApplicationModuleListener`) calls `AuditLogService.record` without a dedupe key, so a redelivered event after a failed completion could write a duplicate audit row. | Add an idempotency key (event id) or unique constraint if exact-once audit rows are required. |
| KI-FINAL-15 | Course catalogue | Open. `CourseSpecification.byFilter` does not filter on category status; making a category PRIVATE leaves courses already in it visible in the public catalogue (the service only stops new assignments). | Confirm intended behaviour; add a category-status predicate if PRIVATE must hide courses. |
| KI-FINAL-16 | Assessment and accessibility scope | Open. `QuestionType` has a single `MULTIPLE_CHOICE` with one `correct_answer` string (no multi-select). No caption/transcript fields exist for media in code or migrations. | Out of current scope; document as a limitation in the report. |
| KI-FINAL-17 | Offline sync | Open, by design. `OfflineSyncService` returns REJECTED `COURSE_NOT_AVAILABLE` without storing a receipt when the course is hidden or back to DRAFT, so the client may resend after restoration. | Clients must keep and retry such operations; track `operationId` separately. |
| KI-FINAL-18 | Admin statistics | Open, cost not measured. `LearningApi.allCourseStats()` loads non-DROPPED enrolments per course to compute mean progress (N+1 per course). | Measure with large data; replace with an aggregate query if slow. |


## Previously reported issues

Resolved in current source (evidence is the named class; regression tests live under `src/test/java`):

| Topic | Evidence |
|---|---|
| Assessment authorization, ownership and lifecycle | `AssessmentExecutionService` (`requireCoursePermission`, `GRADES_ALREADY_PUBLISHED`), `AssessmentAuthoringService` |
| Offline sync receipts and idempotency | `OfflineSyncService`, `SyncOperationEntity`, `SyncOperationCleanupService` |
| Autosave and attempt expiry job | `AttemptDraftService`, `AttemptExpiryService` |
| Rate limiting | `RateLimitFilter`, `KeyedRateLimiter` (limits are per instance, see KI-FINAL-08) |
| Forgot/reset password with session revocation | `PasswordResetEmailSender` flow in the auth API (mail delivery is a stub, see KI-FINAL-09) |
| Modulith event persistence and architecture check | `event_publication` table, `ModularityTests` |
| Exact public catalogue routes, category PUBLIC/PRIVATE administration | `SecurityConfig`, `AdminCategoryController`, `CategoryService` |

Not re-verified by a browser run: token revocation was listed as fixed by the task context but its class was not inspected in this pass. Items KI-FINAL-01 to KI-FINAL-07 were kept as written; KI-FINAL-04 was re-checked (`ci.yaml` runs only `./mvnw -B -ntp verify`).
