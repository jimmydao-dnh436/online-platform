# Reusable learning content for a local review

This is a **manual** seed for the current Spring Boot API. It does not run at application startup and does not bypass business rules with direct SQL. Titles and lesson copy are original educational content and contain no “demo” labels. The data is intended for a disposable local/staging database, not production.

It prepares three public categories, three published courses, twelve text lessons in six sections, and four published assessments (three PRACTICE and one GRADED, eight questions in total). It also creates two fictional accounts and enrols the learner in all three courses:

| Username | Display name | Role in this sample |
|---|---|---|
| `taylor.nguyen` | Taylor Nguyen | Course owner and assessment author |
| `jordan.lee` | Jordan Lee | Enrolled learner with untouched progress |

Both addresses use the reserved `example.org` domain; no real person receives mail. The script does not set a fixed password. Give it a strong password through `SEED_ACCOUNT_PASSWORD`, record that password in your secure local handover notes, and do not commit it. An existing ADMIN account is needed to create categories. It may be the optional application admin seed; supply its credentials through environment variables. The script does not create or change ADMIN credentials.

> This folder has two loaders. `seed.mjs` is the small one described first. `index.mjs` fills a whole catalogue; see [Full catalogue](#full-catalogue).

## Run

Start the backend with PostgreSQL; Flyway applies migrations V1–V25. From the repository root, with Node.js 20 or newer:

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

1. Open the public `/courses` page: search for “SQL”, “HTTP”, or “Accessible”. Each course has a complete outline and readable lesson content.
2. Sign in as `jordan.lee` with the supplied sample password. `/learn` has three enrolled courses with progress untouched, so you can test resume, position saving and lesson completion.
3. Sign in as `taylor.nguyen` to inspect courses and assessment authoring. The SQL course includes a GRADED assessment with a multiple-choice and an essay question; the other assessments are PRACTICE.
4. Sign in as ADMIN and inspect the three categories and courses. The names are ordinary catalogue content; no placeholder images or external video links are required.

## Full catalogue

`index.mjs` creates 6 categories, 26 courses (24 published), 19 accounts, enrolments with progress, discussions and moderation cases. It waits for the login and registration rate limit, so a first run takes several minutes.

```powershell
node scripts/seed-demo/index.mjs --dry-run
$env:ADMIN_USERNAME = Read-Host 'Existing ADMIN username'
$env:ADMIN_PASSWORD = Read-Host 'Existing ADMIN password'
node scripts/seed-demo/index.mjs
```

`API_BASE_URL` changes the target (default `http://localhost:8080/api/v1`). One password is generated for all accounts, unless `SEED_PASSWORD` is set, and saved in the Git-ignored file `.seed-accounts.local`.

Eight of the courses use real lectures from [MIT OpenCourseWare](https://ocw.mit.edu/): title, description, picture, lecture titles, summaries, video links and exact lengths.

- `ocw-selection.mjs` chooses the courses and lectures. Subtitle, level, requirements and chapter names are written by hand there.
- `fetch-ocw.mjs` reads the public OCW and archive.org data and writes `ocw-courses.json`. Run it only after changing the selection; the loader itself reads the committed file.
- The material is licensed under [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/): **non-commercial use only**, with credit. Every course description names the lecturers, the source and the licence; keep that text. The project is not affiliated with or endorsed by MIT.
- Pictures and videos are linked, not copied, so they need a connection.

A database filled before 24 December 2026 still shows `[Demo]` in its titles. Run `remove-demo-labels.sql` once (the command is in the file) before the next `index.mjs`; otherwise the loader creates the renamed courses a second time.

## Re-run behavior and safety

The script looks up accounts, categories, courses, sections, lessons and assessments by their stable names. It creates only missing records and leaves an already published course untouched. A partly authored DRAFT course can be completed on a later run. It stops instead of changing a pre-existing PRIVATE category, HIDDEN course, or partially authored assessment whose questions cannot be checked safely through the API. It never deletes data. If one of the fictional usernames exists with a different password, login fails and the script stops rather than taking over the account.

The normal authentication rate limit may pause the script briefly and retry. It prints neither passwords nor tokens. Keep sample-account passwords out of screenshots, Git and the final report; share them separately for the evaluator.
