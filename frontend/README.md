# LearnAnywhere frontend

React 19, TypeScript, React Router, Vite 8, and Tailwind CSS 4. Routes currently include public catalogue and authentication pages, authenticated account, instructor authoring, and learning/player pages, plus an administrator console. See [the current architecture and API map](../docs/final/ARCHITECTURE_AND_API.md).

```powershell
npm ci
Copy-Item .env.example .env.local
npm run dev
npm run build
npm run lint
```

`VITE_API_BASE_URL` must be the browser-reachable API prefix, such as `http://localhost:8080/api/v1` locally. Vite embeds it when building; changing the server environment after deployment will not change an existing bundle. The production build warns when it is unset and then falls back to localhost, which is unsuitable for a public deployment.

The UI now has learner assessment, attempt and result pages, plus instructor authoring and grading pages. An author-only `GET /assessments/{id}/authoring` endpoint lets instructors reopen a draft. The player can save unlocked **TEXT** lessons to IndexedDB, keep a device-local progress queue and replay it through `POST /learning/sync` after reconnect. Learners can save PRACTICE assessment packages, answer locally and sync the result through `POST /offline/sync`. The production build registers a service worker and web app manifest for the application shell. External video and documents still require a network connection. Offline browser behavior and installation need a full device test before claiming the final requirement. See [advanced-component evaluation](../docs/final/ADVANCED_EVALUATION.md) for measurement criteria.

Run the isolated mocked assessment browser check with `npm run test:ui`. It uses port 5174 and does not require a database. The broader E2E suite below still requires a disposable backend database.

Playwright configuration is in `playwright.config.ts`. Its tests require a reachable backend, browser installation, and test accounts; several tests call the API directly and do not prove equivalent browser UI. Run them only against a disposable database:

```powershell
npx playwright install chromium
npx playwright test
```
