$ErrorActionPreference = 'Stop'
$scriptPath = Join-Path $PSScriptRoot 'seed-learning.js'
if (!(Test-Path -LiteralPath $scriptPath)) { throw 'Learning seed JavaScript file not found.' }

# Run seed-demo.ps1 first. MongoDB must already be running.
$script = Get-Content -LiteralPath $scriptPath -Raw -Encoding UTF8
$script | docker exec -i practice-mongodb mongosh --quiet --file /dev/stdin
if ($LASTEXITCODE -ne 0) { throw "MongoDB learning seed failed (exit code $LASTEXITCODE)." }
