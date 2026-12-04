$envFile = Join-Path $PSScriptRoot ".env"

if (-not (Test-Path $envFile)) {
    throw ".env file not found: $envFile"
}

$config = @{}
Get-Content $envFile | ForEach-Object {
    $line = $_.Trim()
    if ($line -match '^([^#=]+)=(.*)$') {
        $config[$matches[1].Trim()] = $matches[2].Trim().Trim('"').Trim("'")
    }
}

$required = @("PSQL_PATH", "DB_HOST", "DB_PORT", "DB_USER", "DB_NAME", "OUTPUT_DIR")
foreach ($key in $required) {
    if (-not $config[$key]) {
        throw "Missing required setting in .env: $key"
    }
}

$psql = $config["PSQL_PATH"]

if (-not (Test-Path $psql)) {
    throw "psql.exe not found: $psql"
}

if ($config["DB_PASSWORD"]) {
    $env:PGPASSWORD = $config["DB_PASSWORD"]
}

$outputDir = $config["OUTPUT_DIR"]
Get-ChildItem $outputDir -Filter "*.csv" -File | Remove-Item
New-Item -ItemType Directory -Force -Path $outputDir | Out-Null

$connection = @(
    "-h", $config["DB_HOST"],
    "-p", $config["DB_PORT"],
    "-U", $config["DB_USER"],
    "-d", $config["DB_NAME"],
    "--no-psqlrc",
    "-v", "ON_ERROR_STOP=1"
)

$tables = & $psql @connection -At -c "
    SELECT tablename
    FROM pg_tables
    WHERE schemaname = 'public'
    ORDER BY tablename;
"

if ($LASTEXITCODE -ne 0) {
    throw "Failed to retrieve table names."
}

foreach ($table in $tables) {
    $table = $table.Trim()
    if (-not $table) { continue }

    $outputFile = (Join-Path $outputDir "$table.csv").Replace('\', '/')
    $safeTable = $table.Replace("'", "''")
    $safePath = $outputFile.Replace("'", "''")

    $query = "\copy (
        SELECT
            column_name,
            data_type,
            is_nullable,
            column_default,
            character_maximum_length,
            numeric_precision,
            numeric_scale
        FROM information_schema.columns
        WHERE table_schema = 'public'
          AND table_name = '$safeTable'
        ORDER BY ordinal_position
    ) TO '$safePath' WITH (FORMAT CSV, HEADER TRUE)"

    Write-Host "Exporting $table..."
    & $psql @connection -q -c $query

    if ($LASTEXITCODE -ne 0) {
        Write-Warning "Failed to export $table"
    }
}

Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue

Write-Host "Export completed: $outputDir"