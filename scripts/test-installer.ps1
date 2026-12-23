[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$Installer,
    [Parameter(Mandatory)][string]$UpgradeInstaller
)
$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$first = (Resolve-Path -LiteralPath $Installer).Path
$second = (Resolve-Path -LiteralPath $UpgradeInstaller).Path
if ($first -eq $second) { throw 'Forneca dois instaladores com versoes distintas.' }
foreach ($package in @($first, $second)) {
    $receipt = Get-Content -Raw -LiteralPath ($package + '.sha256')
    if ($receipt -notmatch '^([0-9a-fA-F]{64})\s' -or (Get-FileHash -LiteralPath $package).Hash -ne $Matches[1]) {
        throw "SHA-256 divergente: $package"
    }
}
$registry = @('HKCU:\Software\Microsoft\Windows\CurrentVersion\Uninstall',
              'HKLM:\Software\Microsoft\Windows\CurrentVersion\Uninstall',
              'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Uninstall')
$existing = Get-ChildItem -LiteralPath $registry -ErrorAction SilentlyContinue | Get-ItemProperty |
    Where-Object DisplayName -EQ 'YouFy'
if ($existing) { throw 'Ja existe uma instalacao de YouFy. Use uma conta/VM de teste sem o aplicativo.' }
$work = Join-Path $project ('.local/install-smoke-' + [guid]::NewGuid().ToString('N'))
$installed = Join-Path $work 'application'
$profile = Join-Path $work 'profile'
New-Item -ItemType Directory -Path $work -Force | Out-Null

function Install([string]$origin) {
    $process = Start-Process -FilePath $origin -ArgumentList "/S /D=$installed" -PassThru -Wait -WindowStyle Hidden
    if ($process.ExitCode) { throw "Instalacao falhou: $($process.ExitCode)" }
    if (-not (Test-Path -LiteralPath (Join-Path $installed 'YouFy.exe'))) { throw 'Executavel nao encontrado.' }
}

function Probe([string]$stage) {
    & node.exe (Join-Path $project 'electron/tests/installed-smoke.cjs') (Join-Path $installed 'YouFy.exe') $profile $stage
    if ($LASTEXITCODE -ne 0) { throw "Falha no smoke do pacote: $stage." }
}

try {
    Install $first
    Probe 'install'
    $manifest = Join-Path $installed 'resources/manifest.json'
    $initial = (Get-Content -Raw -LiteralPath $manifest | ConvertFrom-Json).version
    Install $second
    $updated = (Get-Content -Raw -LiteralPath $manifest | ConvertFrom-Json).version
    if ([version]$updated -le [version]$initial) { throw 'A versao instalada nao foi atualizada.' }
    Probe 'upgrade'
} finally {
    $uninstaller = Join-Path $installed 'Uninstall YouFy.exe'
    if (Test-Path -LiteralPath $uninstaller) {
        $uninstall = Start-Process -FilePath $uninstaller -ArgumentList '/S' -PassThru -Wait -WindowStyle Hidden
        if ($uninstall.ExitCode) { throw "Desinstalacao falhou: $($uninstall.ExitCode)" }
    }
}
if (Test-Path -LiteralPath (Join-Path $installed 'YouFy.exe')) { throw 'A desinstalacao deixou o executavel.' }
if (-not (Test-Path -LiteralPath (Join-Path $profile 'db/youfy.sqlite'))) { throw 'Banco ausente apos desinstalar.' }
Write-Output 'Instalacao, atualizacao, encerramento e preservacao do banco apos desinstalar verificados.'
