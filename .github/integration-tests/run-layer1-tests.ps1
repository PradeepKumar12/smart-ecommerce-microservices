$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
Set-Location $repoRoot

try {
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Write-Output 'ERROR: Docker CLI is not installed or is not on PATH.'
        Write-Output '❌ Layer 1 integration tests FAILED'
        exit 1
    }

    docker info *> $null
    if ($LASTEXITCODE -ne 0) {
        throw 'Docker is not running. Start Docker and retry.'
    }

    .\mvnw.cmd clean verify '-Dgroups=Layer1'
    if ($LASTEXITCODE -ne 0) {
        throw 'Layer 1 Maven tests failed.'
    }

    node .\scripts\phase-12-e2e.mjs
    if ($LASTEXITCODE -ne 0) {
        throw 'Gateway end-to-end scenarios failed.'
    }

    Write-Output '✅ Layer 1 integration tests PASSED'
    exit 0
} catch {
    Write-Output "ERROR: $($_.Exception.Message)"
    Write-Output '❌ Layer 1 integration tests FAILED'
    exit 1
}
