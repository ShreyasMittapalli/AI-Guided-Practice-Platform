# Run from any directory. Use an isolated ClickHouse database for retry/replay tests.
param([switch]$FullSuite)

$ErrorActionPreference = 'Stop'
$schema = (Resolve-Path (Join-Path $PSScriptRoot '../backend/clickhouse')).Path
$previous = $env:TEST_CLICKHOUSE_PASSWORD
$previousPassword = $env:CLICKHOUSE_PASSWORD
$container = $null
Push-Location (Join-Path $PSScriptRoot '../backend')
try {
    $env:TEST_CLICKHOUSE_PASSWORD = [Guid]::NewGuid().ToString('N')
    $env:CLICKHOUSE_PASSWORD = $env:TEST_CLICKHOUSE_PASSWORD
    $container = docker run -d --rm -p 127.0.0.1:18124:8123 -e CLICKHOUSE_PASSWORD -e CLICKHOUSE_USER=practice `
        -e CLICKHOUSE_DB=practice --mount "type=bind,source=$schema,target=/docker-entrypoint-initdb.d,readonly" `
        clickhouse/clickhouse-server:25.8
    if ($LASTEXITCODE) { $container = $null; throw 'Cannot start test ClickHouse' }
    $env:CLICKHOUSE_PASSWORD = $previousPassword
    $ready = $false
    for ($i = 0; $i -lt 45; $i++) {
        Start-Sleep -Seconds 1
        try {
            $ready = (Invoke-RestMethod -Uri 'http://127.0.0.1:18124/ping' -TimeoutSec 2).Trim() -eq 'Ok.'
            if ($ready) { break }
        } catch { continue }
    }
    if (!$ready) { throw 'ClickHouse startup timed out' }
    if ($FullSuite) {
        mvn -B test
    } else {
        mvn -B '-Dtest=AnalyticsTest' test
    }
    if ($LASTEXITCODE) { throw 'Analytics tests failed' }
} finally {
    if ($container) { docker stop $container | Out-Null }
    $env:TEST_CLICKHOUSE_PASSWORD = $previous
    $env:CLICKHOUSE_PASSWORD = $previousPassword
    Pop-Location
}
