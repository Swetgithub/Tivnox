param(
    [Parameter(Mandatory = $true)]
    [string]$OutFile
)

$ErrorActionPreference = "Stop"
if (-not $env:DB_URL) {
    Write-Error "Set DB_URL to a postgres URL. This script does not pick a production host."
}
$dump = Get-Command pg_dump -ErrorAction SilentlyContinue
if (-not $dump) {
    Write-Error "pg_dump is not on PATH. Backup was not run."
}
& pg_dump --dbname=$env:DB_URL --no-owner --no-privileges --file=$OutFile
Write-Output "Wrote $OutFile"
