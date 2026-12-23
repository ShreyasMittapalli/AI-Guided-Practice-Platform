param(
  [string]$Phone,
  [string]$Username,
  [Parameter(Mandatory = $true)][string]$Email
)
$ErrorActionPreference = 'Stop'

if ([string]::IsNullOrWhiteSpace($Phone) -eq [string]::IsNullOrWhiteSpace($Username)) {
  throw 'Provide exactly one of -Phone or -Username.'
}
if ($Email -notmatch '^[^\s@]+@[^\s@]+\.[^\s@]+$') {
  throw 'A valid -Email address is required.'
}

$scriptPath = Join-Path $PSScriptRoot 'register-email.js'
if (!(Test-Path -LiteralPath $scriptPath)) { throw 'Register email JavaScript file not found.' }

$phoneJson = if ([string]::IsNullOrWhiteSpace($Phone)) { 'null' } else { $Phone | ConvertTo-Json -Compress }
$usernameJson = if ([string]::IsNullOrWhiteSpace($Username)) { 'null' } else { $Username.Trim().ToLower() | ConvertTo-Json -Compress }
$emailJson = $Email.Trim().ToLower() | ConvertTo-Json -Compress

$prefix = "const TARGET_PHONE = $phoneJson;`nconst TARGET_USERNAME = $usernameJson;`nconst TARGET_EMAIL = $emailJson;`n"
$script = $prefix + (Get-Content -LiteralPath $scriptPath -Raw -Encoding UTF8)
$script | docker exec -i practice-mongodb mongosh --quiet --file /dev/stdin
if ($LASTEXITCODE -ne 0) { throw "Register email failed (exit code $LASTEXITCODE)." }
