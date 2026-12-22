# Demo of the Learning and Administration modules

Needs: JDK 25, PostgreSQL running locally, Windows PowerShell 5.1 or newer (not cmd).

1. Create the database once: `CREATE DATABASE onlineplatform_demo` (user and password: `DEMO_DB_USER`, `DEMO_DB_PASSWORD`, default `postgres`).
2. From the project root, in PowerShell, set the variables the server needs and start it. The `demo` profile drops and recreates the Learning and Administration tables on every start:
   ```
   $env:JWT_SECRET = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
   $env:DEMO_DB_PASSWORD = Read-Host "PostgreSQL password"
   .\mvnw.cmd spring-boot:run "-Djava.version=25" "-Dspring-boot.run.profiles=demo"
   ```
   `JWT_SECRET` is a throw-away key that exists only in this window; the server does not start without it.
   Skip the `DEMO_DB_PASSWORD` line if the password of the `postgres` user is `postgres`.
3. When the log shows `Started OnlinePlatformApplication`, in a second window, from the project root:
   `powershell -ExecutionPolicy Bypass -File .\demo\run-demo.ps1`
   The result is written to `demo\demo-output.txt`.

Sample data (fixed ids, package `demo`): 4 users, 3 courses (2 published, 1 draft), 6 lessons, 2 open reports.
The `demo` profile replaces the Course, Account and Interaction interfaces with in-memory stand-ins (`@Primary` beans), although the real modules now implement them.
In the `demo` profile the Learning and Administration endpoints identify the caller by the `X-User-Id` and `X-User-Role` headers instead of an access token (`DemoSecurityConfig`). Outside that profile they always need an access token.
