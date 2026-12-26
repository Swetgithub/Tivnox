# Write infra/.env with random secrets. Refuse to overwrite an existing file.
$ErrorActionPreference = "Stop"

$root = Split-Path -Parent $PSScriptRoot
$target = Join-Path $root "infra\.env"
$example = Join-Path $root "infra\.env.example"

if (Test-Path $target) {
    Write-Error "infra/.env already exists. It was not changed."
}

function New-Secret {
    $bytes = New-Object byte[] 32
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    return ([System.BitConverter]::ToString($bytes) -replace "-", "").ToLowerInvariant()
}

$text = Get-Content -Raw -Path $example
$text = $text -replace "(?m)^POSTGRES_PASSWORD=.*$", "POSTGRES_PASSWORD=$(New-Secret)"
$text = $text -replace "(?m)^DB_MIGRATION_PASSWORD=.*$", "DB_MIGRATION_PASSWORD=$(New-Secret)"
$text = $text -replace "(?m)^DB_PASSWORD=.*$", "DB_PASSWORD=$(New-Secret)"
$text = $text -replace "(?m)^JWT_SIGNING_KEY=.*$", "JWT_SIGNING_KEY=$(New-Secret)"
$text = $text -replace "(?m)^TOTP_ENCRYPTION_KEY=.*$", "TOTP_ENCRYPTION_KEY=$(New-Secret)"

$utf8 = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText($target, $text, $utf8)
Write-Output "Wrote infra/.env"
Write-Output "Set TIVNOX_SUPERADMIN_EMAIL and TIVNOX_SUPERADMIN_PASSWORD in infra/.env before the first prod start."
Write-Output "This script does not invent a platform admin password."
