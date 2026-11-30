# online-platform

## Settings (.vscode/settings.json)
{
    "java.configuration.updateBuildConfiguration": "interactive",
    "java.compile.nullAnalysis.mode": "disabled",
    "files.associations": {"*.css": "tailwindcss"},
    "rainbow_csv.virtual_alignment_mode": "always",
    "rainbow_csv.virtual_alignment_char": "space",
    "python.terminal.useEnvFile": true
}

## Set up .env
"Create a .env file"
"provide DB_NAME, DB_USER, DB_PASSWORD, DB_URL, DB_USERNAME, JWT_SECRET, ADMIN_EMAIL, ADMIN_USERNAME, ADMIN_PASSWORD"
example:
DB_NAME=online_platform
DB_USER=postgres
DB_PASSWORD=quynhan2006
DB_URL=jdbc:postgresql://localhost:5432/online_platform 
DB_USERNAME=postgres
JWT_SECRET=nHffCgucddgBAJkT8RUzUYUnAwqsoqi6mTBrtW+d0DQ=
ADMIN_EMAIL=danghoangquynhan321@gamil.com
ADMIN_USERNAME=quynhan
ADMIN_PASSWORD=Hackingtothegate2000*

## Activate database
docker compose up -d

## Run backend
.\mvnw.cmd spring-boot:run

## Run frontend
cd frontend
npm run dev

## View live database
"just open pdAdmin4, register servers for the database"

## End session
"Ctrl+C for server and client, docker compose down( -v)?"