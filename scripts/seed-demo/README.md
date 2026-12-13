# Reusable learning content for a local review

This is a **manual** seed for the current Spring Boot API. It does not run at application startup, use the legacy `demo` profile, or bypass business rules with direct SQL. Titles and lesson copy are original educational content and contain no “demo” labels. The data is intended for a disposable local/staging database, not production.

It prepares **8 public categories**, **16 published courses** (across `BEGINNER`, `INTERMEDIATE`, and `ADVANCED` levels), **92 lessons** covering all four material types (`VIDEO` with direct Harvard CS50 / MIT OCW / freeCodeCamp / Google Chrome Developers lectures plus two native HTML5 `.mp4` clips, `DOCUMENT`, `SLIDES`, and offline-ready `TEXT` lessons), and **33 questions** across `PRACTICE` and `GRADED` (MCQ + Essay) assessments. It also creates two fictional accounts and enrols the learner in all 16 courses:

| Username | Display name | Role in this sample |
|---|---|---|
| `taylor.nguyen` | Taylor Nguyen | Course owner and assessment author |
| `jordan.lee` | Jordan Lee | Enrolled learner with untouched progress |

Both addresses use the reserved `example.org` domain; no real person receives mail. The script does not set a fixed password. Give it a strong password through `SEED_ACCOUNT_PASSWORD`, record that password in your secure local handover notes, and do not commit it. An existing ADMIN account is needed to create categories. It may be the optional application admin seed; supply its credentials through environment variables. The script does not create or change ADMIN credentials.

## Run

Start the **normal** backend profile with PostgreSQL and migrations V1–V22. Do not use `spring.profiles.active=demo`: that old profile resets tables and uses stand-in services. From the repository root, with Node.js 20 or newer:

```powershell
node scripts/seed-demo/seed.mjs --check
$env:SEED_API_BASE_URL = 'http://localhost:8080/api/v1'
$env:SEED_ADMIN_IDENTIFIER = Read-Host 'Existing ADMIN username or email'
$env:SEED_ADMIN_PASSWORD = Read-Host 'Existing ADMIN password'
$env:SEED_ACCOUNT_PASSWORD = Read-Host 'Password for the two fictional accounts'
node scripts/seed-demo/seed.mjs
```

The password must meet the Account rule: 8–72 printable ASCII characters, with an uppercase letter, a digit and punctuation. `Read-Host` keeps the value out of shell history, although the input itself is visible; use a private terminal. Clear the three password/identity environment variables when finished:

```powershell
Remove-Item Env:SEED_ADMIN_PASSWORD,Env:SEED_ACCOUNT_PASSWORD,Env:SEED_ADMIN_IDENTIFIER
```

The default API URL is localhost. To target a remote staging API, set `SEED_API_BASE_URL` explicitly and pass `--allow-remote`; verify that the environment is disposable before doing so. A production system should use its own curated data and secure account provisioning.

## What to try after loading

1. Open the public `/courses` page: browse all **16 courses** with thumbnails, filter across **8 categories** and 3 levels, or search for “SQL”, “Python”, “Docker”, “AI”, “Cybersecurity”, or “PWA”.
2. Sign in as `jordan.lee` with the supplied sample password. `/learn` lists all **16 enrolled courses** with untouched progress so you can test video playback (`VIDEO`), external lecture notes/slides (`DOCUMENT`/`SLIDES`), offline-ready reading (`TEXT`), progress saving, resume, and `PRACTICE`/`GRADED` assessments.
3. Sign in as `taylor.nguyen` to inspect all 16 authored courses, edit sections/lessons, grade submitted `GRADED` essay attempts (in SQL, Python, Docker, Testing & CI/CD, and Cybersecurity courses), and publish grades.
4. Sign in as `ADMIN` (`/admin`) to inspect the dashboard metrics, 8 public categories, 16 courses, users, and audit logs.

## Re-run behavior and safety

The script looks up accounts, categories, courses, sections, lessons and assessments by their stable names. It creates only missing records and leaves an already published course untouched. A partly authored DRAFT course can be completed on a later run. It stops instead of changing a pre-existing PRIVATE category, HIDDEN course, or partially authored assessment whose questions cannot be checked safely through the API. It never deletes data. If one of the fictional usernames exists with a different password, login fails and the script stops rather than taking over the account.

The normal authentication rate limit may pause the script briefly and retry. It prints neither passwords nor tokens. Keep sample-account passwords out of screenshots, Git and the final report; share them separately for the evaluator.
