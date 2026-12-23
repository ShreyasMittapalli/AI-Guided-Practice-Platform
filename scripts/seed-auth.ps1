$ErrorActionPreference = 'Stop'
$scriptPath = Join-Path $PSScriptRoot 'seed-auth.js'
if (!(Test-Path -LiteralPath $scriptPath)) { throw 'Auth seed JavaScript file not found.' }

# MongoDB must already be running with the rs0 replica set initialized.
$script = Get-Content -LiteralPath $scriptPath -Raw -Encoding UTF8
$script | docker exec -i practice-mongodb mongosh --quiet --file /dev/stdin
if ($LASTEXITCODE -ne 0) { throw "Auth seed failed (exit code $LASTEXITCODE)." }
