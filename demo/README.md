# Demo of the Learning and Administration modules

Needs: JDK 25, PostgreSQL running locally, Windows PowerShell 5.1 or newer.

1. Create the database once: `CREATE DATABASE onlineplatform_demo` (user and password: `DEMO_DB_USER`, `DEMO_DB_PASSWORD`, default `postgres`).
2. From the project root, start the server. The `demo` profile drops and recreates the Learning and Administration tables on every start:
   `.\mvnw.cmd spring-boot:run "-Djava.version=25" "-Dspring-boot.run.profiles=demo"`
3. In a second window, from the project root:
   `powershell -ExecutionPolicy Bypass -File .\demo\run-demo.ps1`
   The result is written to `demo\demo-output.txt`.

Sample data (fixed ids, package `demo`): 4 users, 3 courses (2 published, 1 draft), 6 lessons, 2 open reports.
The Course, Account and Interaction modules are in-memory stand-ins, because those modules do not implement their public interfaces yet.
