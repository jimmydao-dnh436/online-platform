# LearnAnywhere

LearnAnywhere is a course platform built with a React 19 and TypeScript frontend, a Java 25 / Spring Boot 4 modular-monolith API, and PostgreSQL. This describes the checked-out `feat/fix-backend` source, including uncommitted files; a deployed release may differ.

## Read first

- [Final report draft](docs/final/FINAL_REPORT.md) states what the current source implements and what remains unverified.
- [Installation and reproduction](docs/final/INSTALL_AND_DEMO.md) gives local and Docker instructions.
- [Architecture and API inventory](docs/final/ARCHITECTURE_AND_API.md) maps modules, requests, and events.
- [Verification and open issues](docs/qa/TEST_REPORT.md) records reproducible checks.
- [Submission checklist](docs/final/SUBMISSION_CHECKLIST.md) tracks items that require team-owned links or accounts.

## Local development

Install JDK 25, Node.js compatible with Vite 8, and PostgreSQL 17. Create a local `.env` from `.env.example` and set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and a fresh `JWT_SECRET`. Never commit `.env` or real credentials. The backend imports that file and uses Flyway migrations; Hibernate schema generation is disabled.

```powershell
.\mvnw.cmd spring-boot:run
```

In a second terminal:

```powershell
cd frontend
npm ci
npm run dev
```

Set `VITE_API_BASE_URL=http://localhost:8080/api/v1` in `frontend/.env.local` for local development. A deployed frontend **must** supply its public API URL at build time. See the installation guide before using Docker or deploying.

## Checks

```powershell
.\mvnw.cmd test
cd frontend
npm run build
npm run lint
```

PostgreSQL integration tests require a disposable test database and `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`. Playwright additionally requires a running backend, browser binary, and test admin account; its API-driven cases create data. See the test report for observed results and limits. `.github/workflows/ci.yaml` runs Maven verification on pull requests and pushes to `main`; it does not currently build the frontend or deploy the application.
