param(
    [string]$OutFile = "tivnox-images.tar"
)

$ErrorActionPreference = "Stop"
$server = if ($env:TIVNOX_SERVER_IMAGE) { $env:TIVNOX_SERVER_IMAGE } else { "tivnox-server:local" }
$console = if ($env:TIVNOX_CONSOLE_IMAGE) { $env:TIVNOX_CONSOLE_IMAGE } else { "tivnox-console:local" }

if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Error "docker is not installed. Images were not exported."
}

& docker save -o $OutFile $server $console
if ($LASTEXITCODE -ne 0) {
    Write-Error "docker save failed. Images were not exported."
}
Write-Output "Wrote $OutFile"
Write-Output "On the other machine: docker load -i $OutFile"
