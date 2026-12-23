# Hướng 7 advanced-component evaluation

**Status:** evaluation protocol and evidence audit, 12 December 2026, with the results of 23 December 2026 added under "Source evidence and limits". This is not a claim of a completed PWA evaluation.

## Proposed demonstration and measurements

The project brief's Hướng 7 requires installation as a PWA, offline lesson access, queued operations with reconnection sync, and accessibility support with tests. An evaluator should be able to perform this sequence on a production-like browser build:

1. Install the web app and open a published course while online; cache a designated lesson with text or permitted media.
2. Switch the browser/device offline; reload the app, reopen the cached lesson, move progress and complete it. Record network requests, UI state and local queue contents without exposing tokens.
3. Reconnect; send each operation once, simulate a lost acknowledgement and retry, then confirm one server effect and the expected furthest-progress rule.
4. Sign in as a different account; confirm previous account's cached private lesson and queue are not shown or synced as the new user.
5. Complete the same path using keyboard navigation and a screen reader; check focus, names/roles and contrast at mobile widths and 200% zoom.

| Measure | Baseline or comparison | Required evidence | Current measured result |
|---|---|---|---|
| Offline lesson opening after reload | Uncached lesson should be unavailable without network | Browser recording, service worker/cache inspection | TEXT lesson cache ("Save text lessons offline") is implemented; practice offline/reconnect passed with a mocked API; real-backend lesson flow not measured |
| Queued progress after reconnection | Online progress before disconnect | Queue count, sync response, final server progress | Practice queue and reconnect passed in `04-assessment-ui.spec.ts` (mocked API); progress queue not measured against the real backend |
| Lost-ACK retry / duplicate suppression | Same operation ID submitted twice | Sanitized API responses and one resulting progress record | Backend suite passed on a throwaway PostgreSQL 17 database (1,244 tests, 12 Dec 2026); `03-offline-sync` exercises the API directly; browser run pending |
| Conflicting positions | Older and newer position for same lesson | Final position and ordered operation IDs | Backend suite passed (see above); `03-offline-sync` exercises the API directly; browser run pending |
| Installability | Browser install prompt / manifest audit | Manifest, icons, service worker and install screenshot | Manifest and service worker added; `05-pwa-shell.spec.ts` (production build, offline reload) passed on 12 Dec 2026; install prompt screenshot pending |
| Accessibility | Keyboard-only and automated audit | Test log, viewport, screen reader/browser versions, issue list | `04-a11y-responsive` (keyboard flow, viewports, preferences API) passed in the 12 Dec 2026 core run; screen reader and Lighthouse numbers not remeasured (Unverified) |

The frontend now saves PRACTICE packages to IndexedDB, lets a learner answer locally and queues a result for `POST /offline/sync`. A mocked browser test (`04-assessment-ui.spec.ts`, 3 passed on 12 Dec 2026 after preloading the offline practice route chunk) passed the offline/reconnect path. The final report should still distinguish that check from a browser run against the real backend and PostgreSQL.

## Source evidence and limits

- 23 December 2026 (reported by the team, real backend on a fresh PostgreSQL 17 database): backend `clean verify` 1,327 tests with 0 failures; core specs 01-04 11/11; `05-pwa-shell` 2/2 (shell reload and every build chunk offline); mocked-API specs 21/21. The service worker now caches every chunk listed in `asset-manifest.json`. Not measured: install prompt, screen reader, Lighthouse and a real-backend offline lesson run in the browser.

- `learning` owns `/learning/sync`, a receipt key scoped to account and operation payload, and per-operation handling.
- `offline` restricts practice package/sync behavior and does not make a GRADED assessment an offline exam.
- `accessibility` stores preference settings; HTML semantics and keyboard behavior need browser verification.
- `frontend/src/router.tsx` now mounts online and offline assessment routes. `frontend/public/sw.js`, `manifest.webmanifest` and `frontend/src/services/offlineLearning.ts` provide app shell cache, account-scoped lesson/package storage and local queues.
- `frontend/e2e/04-assessment-ui.spec.ts` passed online assessment, mocked offline PRACTICE/reconnect and account display settings (3 tests); `05-pwa-shell.spec.ts` passed offline reload of the production app shell (1 test); core specs 01-04 passed (11 tests) against the rebuilt backend, and the full backend suite passed (1,244 tests, 0 failures, 0 skipped). These use mocked API data and do not replace a full backend/database run. Specs 02 and 03 are mostly direct API scenarios (03 uses the browser only for a logout/offline check), so they prove server behavior, not the offline browser UI. Open limits: KI-FINAL-02 and KI-FINAL-17 in [KNOWN_ISSUES.md](../qa/KNOWN_ISSUES.md).

**Conclusion for the final report:** describe Hướng 7 as **partially implemented** until the browser flow and measurements above are completed. If the team elects to narrow the advanced claim, the report and live demo must state the scope and evidence precisely.
