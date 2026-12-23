[CmdletBinding()]
param([switch]$SkipBuild, [ValidatePattern('^\d+\.\d+\.\d+$')][string]$Version, [switch]$DirectoryOnly)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$inputs = Get-Content -Raw -LiteralPath (Join-Path $project 'electron/release-inputs.json') | ConvertFrom-Json
$electron = Get-Content -Raw -LiteralPath (Join-Path $project 'electron/package.json') | ConvertFrom-Json
if (-not $Version) { $Version = $electron.version }
$cache = Join-Path $project '.local/release-inputs'
$stage = Join-Path $project ('.local/package-' + [guid]::NewGuid().ToString('N'))
$app = Join-Path $stage 'app'
$resources = Join-Path $stage 'resources'
$notices = Join-Path $resources 'notices'
$media = Join-Path $project '.local/media'

function Run([string]$program, [string[]]$arguments) {
    & $program @arguments
    if ($LASTEXITCODE -ne 0) { throw "$program terminou com codigo $LASTEXITCODE." }
}

function Verify-Hash([string]$file, [string]$expected) {
    if ((Get-FileHash -Algorithm SHA256 -LiteralPath $file).Hash -ne $expected) { throw "SHA-256 divergente: $file" }
}

function Expand-From([string]$archive, [string]$target) {
    New-Item -ItemType Directory -Path $target -Force | Out-Null
    Run 'tar.exe' @('-xf', $archive, '-C', $target)
}

New-Item -ItemType Directory -Path $app,$resources,$notices,$cache -Force | Out-Null
$javaArchive = Join-Path $cache $inputs.java.name
if (-not (Test-Path -LiteralPath $javaArchive)) {
    $download = $javaArchive + '.partial'
    Run 'curl.exe' @('-fLsS', '--max-time', '180', '-o', $download, $inputs.java.url)
    Verify-Hash $download $inputs.java.sha256
    Move-Item -LiteralPath $download -Destination $javaArchive
}
Verify-Hash $javaArchive $inputs.java.sha256
Expand-From $javaArchive (Join-Path $stage 'jdk')
$runtime = @(Get-ChildItem -LiteralPath (Join-Path $stage 'jdk') -Directory | Where-Object {
    Test-Path -LiteralPath (Join-Path $_.FullName 'bin/java.exe')
})
if ($runtime.Count -ne 1) { throw 'Resolucao ambigua do JRE.' }
Move-Item -LiteralPath $runtime[0].FullName -Destination (Join-Path $resources 'java')

$provenance = Get-Content -Raw -LiteralPath (Join-Path $media 'provenance.json') | ConvertFrom-Json
foreach ($inputFile in $inputs.media) {
    Verify-Hash (Join-Path $media $inputFile.name) $inputFile.sha256
    if (-not ($provenance | Where-Object { $_.Name -eq $inputFile.name -and $_.SHA256 -eq $inputFile.sha256 })) {
        throw "Procedencia ausente: $($inputFile.name)"
    }
}
$mediaTarget = Join-Path $resources 'media'
Expand-From (Join-Path $media $inputs.media[0].name) (Join-Path $stage 'ffmpeg')
$ffmpeg = @(Get-ChildItem -LiteralPath (Join-Path $stage 'ffmpeg') -Filter ffmpeg.exe -File -Recurse)
if ($ffmpeg.Count -ne 1) { throw 'Resolucao ambigua do FFmpeg.' }
$ffmpegTarget = Join-Path $mediaTarget 'ffmpeg'
New-Item -ItemType Directory -Path $ffmpegTarget -Force | Out-Null
Copy-Item -LiteralPath $ffmpeg[0].DirectoryName -Destination (Join-Path $ffmpegTarget 'bin') -Recurse
Copy-Item -LiteralPath (Join-Path $ffmpeg[0].Directory.Parent.FullName 'LICENSE.txt') -Destination (Join-Path $notices 'FFmpeg-LICENSE.txt')
Expand-From (Join-Path $media $inputs.media[2].name) (Join-Path $mediaTarget 'deno')
Copy-Item -LiteralPath (Join-Path $media 'yt-dlp.exe') -Destination $mediaTarget

Push-Location $project
$previousStage = $env:YOUFY_PACKAGE_STAGE
$previousCache = $env:ELECTRON_BUILDER_CACHE
$previousFixture = $env:YOUFY_PACKAGE_FIXTURE
try {
    if (-not $SkipBuild) {
        Push-Location 'backend'
        try { Run '.\mvnw.cmd' @('-B', '-ntp', 'verify') } finally { Pop-Location }
        Run 'npm.cmd' @('run', 'build:frontend')
        Run 'npm.cmd' @('run', 'build:electron')
    }
    foreach ($folder in @('main','preload')) {
        Copy-Item -LiteralPath (Join-Path $project "electron/dist/$folder") -Destination $app -Recurse
    }
    Copy-Item -LiteralPath (Join-Path $project 'frontend/dist/youfy/browser') -Destination (Join-Path $app 'renderer') -Recurse
    @{ name='youfy'; version=$Version; main='main/index.js'; private=$true; description='YouFy desktop'; author='YouFy' } |
        ConvertTo-Json | Set-Content -LiteralPath (Join-Path $app 'package.json') -Encoding Ascii

    New-Item -ItemType Directory -Path (Join-Path $resources 'backend') | Out-Null
    $jar = Join-Path $resources 'backend/youfy-backend.jar'
    Copy-Item -LiteralPath (Join-Path $project 'backend/target/youfy-backend-0.1.0-SNAPSHOT.jar') -Destination $jar
    Copy-Item -LiteralPath (Join-Path $project 'electron/THIRD-PARTY.md') -Destination $notices
    Copy-Item -LiteralPath (Join-Path $project 'node_modules/electron/dist/LICENSE'), (Join-Path $project 'node_modules/electron/dist/LICENSES.chromium.html') -Destination $notices
    $angular = Join-Path $project 'frontend/dist/youfy/3rdpartylicenses.txt'
    Copy-Item -LiteralPath $angular -Destination $notices
    & (Join-Path $PSScriptRoot 'package-notices.ps1') -Jar $jar -Notices $notices -Cache $cache
    $ffmpegVersion = Run (Join-Path $ffmpegTarget 'bin/ffmpeg.exe') @('-version')
    $ffprobeVersion = Run (Join-Path $ffmpegTarget 'bin/ffprobe.exe') @('-version')
    if (($ffmpegVersion -join ' ') -match '--enable-(gpl|nonfree)' -or ($ffmpegVersion -join ' ') -notmatch '--enable-shared') {
        throw 'Esperava uma compilacao compartilhada LGPL do FFmpeg.'
    }
    $manifest = [ordered]@{
        version = $Version; platform = 'win32-x64'; electron = $electron.devDependencies.electron
        electronSource = "https://github.com/electron/electron/releases/tag/v$($electron.devDependencies.electron)"
        java = $inputs.java; media = @($provenance | Where-Object { $_.Name -in $inputs.media.name })
        ffmpeg = $ffmpegVersion; ffprobe = $ffprobeVersion
        files = @(Get-ChildItem -LiteralPath $resources -File -Recurse | Sort-Object FullName | ForEach-Object {
            @{ path = $_.FullName.Substring($resources.Length + 1).Replace('\','/'); sha256 = (Get-FileHash -LiteralPath $_.FullName).Hash.ToLowerInvariant() }
        })
    }
    $manifest | ConvertTo-Json -Depth 6 | Set-Content -LiteralPath (Join-Path $resources 'manifest.json') -Encoding UTF8

    $env:YOUFY_PACKAGE_STAGE = $stage
    $env:ELECTRON_BUILDER_CACHE = Join-Path $project '.local/electron-builder'
    $env:YOUFY_PACKAGE_FIXTURE = if ($Version -ne $electron.version) { '1' } else { '0' }
    $builder = @('--projectDir', 'electron', '--config', 'electron-builder.cjs', '--win', '--x64', '--publish', 'never')
    if ($DirectoryOnly) { $builder += '--dir' }
    Run '.\node_modules\.bin\electron-builder.cmd' $builder
    if (-not $DirectoryOnly) {
        $installer = Join-Path $project "dist/YouFy-Setup-$Version-x64.exe"
        $hash = Get-FileHash -LiteralPath $installer
        "$($hash.Hash.ToLowerInvariant()) *$([IO.Path]::GetFileName($installer))" | Set-Content -LiteralPath ($installer + '.sha256') -Encoding Ascii
        Write-Output $installer
    }
} finally {
    $env:YOUFY_PACKAGE_STAGE = $previousStage
    $env:ELECTRON_BUILDER_CACHE = $previousCache
    $env:YOUFY_PACKAGE_FIXTURE = $previousFixture
    Pop-Location
}
