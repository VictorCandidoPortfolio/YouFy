[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

function Invoke-BuildCheck {
    param([string]$Executable, [string[]]$Arguments)

    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Executable falhou com código $LASTEXITCODE."
    }
}

Push-Location $projectRoot
try {
    Push-Location 'backend'
    try {
        Invoke-BuildCheck '.\mvnw.cmd' @('-B', 'verify')
    } finally {
        Pop-Location
    }

    Invoke-BuildCheck 'npm.cmd' @('run', 'build:frontend')
    Invoke-BuildCheck 'npm.cmd' @('run', 'build:electron')
    Invoke-BuildCheck 'npm.cmd' @('run', 'test:frontend')
    Invoke-BuildCheck 'npm.cmd' @('run', 'test:electron')
} finally {
    Pop-Location
}
