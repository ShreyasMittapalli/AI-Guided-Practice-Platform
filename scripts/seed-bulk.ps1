$ErrorActionPreference = 'Stop'
$scriptPath = Join-Path $PSScriptRoot 'seed-bulk.js'
if (!(Test-Path -LiteralPath $scriptPath)) { throw 'Bulk seed JavaScript file not found.' }
$script = Get-Content -LiteralPath $scriptPath -Raw -Encoding UTF8
$script | docker exec -i practice-mongodb mongosh --quiet --file /dev/stdin
if ($LASTEXITCODE -ne 0) { throw "Bulk MongoDB seed failed (exit code $LASTEXITCODE)." }