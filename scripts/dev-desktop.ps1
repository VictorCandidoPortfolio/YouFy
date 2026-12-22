[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot

Push-Location $projectRoot
$watcher = $null
try {
    Push-Location 'backend'
    try {
        & .\mvnw.cmd -B -ntp package
        if ($LASTEXITCODE -ne 0) { throw 'O build do backend falhou.' }
    } finally { Pop-Location }
    $env:YOUFY_DEVELOPMENT = '1'
    if (-not $env:YOUFY_DATA_DIR) { $env:YOUFY_DATA_DIR = Join-Path $projectRoot '.local/dev-desktop' }
    foreach ($target in @('build:frontend', 'build:electron')) {
        npm.cmd run $target
        if ($LASTEXITCODE -ne 0) { throw "O build $target falhou." }
    }
    $watcher = Start-Process -FilePath (Get-Command node.exe).Source -ArgumentList '../node_modules/@angular/cli/bin/ng.js build youfy --watch --configuration development' -WorkingDirectory (Join-Path $projectRoot 'frontend') -WindowStyle Hidden -PassThru
    npm.cmd exec --offline -- electron electron
    if ($LASTEXITCODE -ne 0) { throw 'O Electron encerrou com erro.' }
} finally {
    if ($watcher -and -not $watcher.HasExited) { Stop-Process -Id $watcher.Id }
    Pop-Location
}
