[CmdletBinding()]
param([switch]$DownloadMedia)

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
$mediaRoot = Join-Path $projectRoot '.local/media'
$releases = @(
    @{ Directory = 'ffmpeg'; Repository = 'FFmpeg-Builds/FFmpeg-Builds'; Tag = 'autobuild-2026-12-20-12-53'; Asset = 'ffmpeg-n9.1-55-g7b14643730-win64-lgpl-shared-9.1.zip' }
    @{ Directory = 'yt-dlp'; Repository = 'yt-dlp/yt-dlp'; Tag = '2026.12.12'; Asset = 'yt-dlp.exe' }
    @{ Directory = 'deno'; Repository = 'denoland/deno'; Tag = 'v2.9.9'; Asset = 'deno-x86_64-pc-windows-msvc.zip' }
)

function Invoke-CheckedCommand {
    param([string]$Executable, [string[]]$Arguments)
    $ErrorActionPreference = 'Continue'
    $output = & $Executable @Arguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "$Executable terminou com erro ($LASTEXITCODE): $($output -join [Environment]::NewLine)"
    }
    return ($output -join [Environment]::NewLine)
}

function Confirm-Output {
    param([string]$Name, [string]$Output, [string]$Pattern)
    if ($Output -notmatch $Pattern) {
        throw "Resultado incompatível para $Name. Esperado: $Pattern."
    }
}

$jdkBin = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin' }
$javac = if ($jdkBin) { Join-Path $jdkBin 'javac.exe' } else { 'javac.exe' }
Confirm-Output 'JDK' (Invoke-CheckedCommand $javac @('-version')) '^javac 21(?:\.|\s|$)'
Confirm-Output 'Node' (Invoke-CheckedCommand 'node.exe' @('--version')) '^v24\.'
Confirm-Output 'npm' (Invoke-CheckedCommand 'npm.cmd' @('--version')) '^11\.'

if ($DownloadMedia) {
    New-Item -ItemType Directory -Path $mediaRoot -Force | Out-Null
    $manifest = foreach ($release in $releases) {
        $releaseUrl = "https://api.github.com/repos/$($release.Repository)/releases/tags/$($release.Tag)"
        $asset = (Invoke-RestMethod -Uri $releaseUrl).assets | Where-Object name -eq $release.Asset
        if (-not $asset -or $asset.digest -notmatch '^sha256:[a-f0-9]{64}$') {
            throw "Ativo ou SHA-256 publicado indisponível: $($release.Asset)"
        }
        $assetPath = Join-Path $mediaRoot $release.Asset
        Invoke-CheckedCommand 'curl.exe' @('--fail', '--location', '--silent', '--show-error', '--max-time', '180', '--output', $assetPath, $asset.browser_download_url) | Out-Null
        $hash = (Get-FileHash -Algorithm SHA256 -LiteralPath $assetPath).Hash
        if ($hash -ne $asset.digest.Substring(7)) {
            throw "SHA-256 divergente: $($release.Asset)"
        }
        if ($assetPath.EndsWith('.zip')) {
            Expand-Archive -LiteralPath $assetPath -DestinationPath (Join-Path $mediaRoot $release.Directory) -Force
        }
        [pscustomobject]@{ Name = $release.Asset; Url = $asset.browser_download_url; SHA256 = $hash }
    }
    $manifest | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $mediaRoot 'provenance.json') -Encoding UTF8
}

$manifestPath = Join-Path $mediaRoot 'provenance.json'
if (-not (Test-Path -LiteralPath $manifestPath)) {
    throw 'Binários de mídia sem registro de procedência. Execute novamente com -DownloadMedia.'
}

$manifest = Get-Content -Raw -LiteralPath $manifestPath | ConvertFrom-Json
foreach ($release in $releases) {
    $record = $manifest | Where-Object Name -eq $release.Asset
    $expectedUrl = "https://github.com/$($release.Repository)/releases/download/$($release.Tag)/$($release.Asset)"
    $assetPath = Join-Path $mediaRoot $release.Asset
    if (-not $record -or $record.Url -ne $expectedUrl -or
        (Get-FileHash -Algorithm SHA256 -LiteralPath $assetPath).Hash -ne $record.SHA256) {
        throw "Procedência ou SHA-256 inválido: $($release.Asset)"
    }
}

$ffmpegFiles = @(Get-ChildItem -LiteralPath (Join-Path $mediaRoot 'ffmpeg') -Filter 'ffmpeg.exe' -File -Recurse)
if ($ffmpegFiles.Count -ne 1) { throw 'A distribuição deve conter um único ffmpeg.exe.' }
$ffmpeg = $ffmpegFiles[0]
$ffprobe = Get-Item -LiteralPath (Join-Path $ffmpeg.DirectoryName 'ffprobe.exe')
$ytDlp = Join-Path $mediaRoot 'yt-dlp.exe'
$deno = Join-Path $mediaRoot 'deno/deno.exe'
$ffmpegVersion = Invoke-CheckedCommand $ffmpeg.FullName @('-version')
$ffprobeVersion = Invoke-CheckedCommand $ffprobe.FullName @('-version')
Confirm-Output 'FFmpeg' $ffmpegVersion '^ffmpeg version n?9\.1(?:[.\s-]|$)'
Confirm-Output 'ffprobe' $ffprobeVersion '^ffprobe version n?9\.1(?:[.\s-]|$)'
if (($ffmpegVersion -split '\s+')[2] -ne ($ffprobeVersion -split '\s+')[2] -or
    $ffmpegVersion -match '--enable-(gpl|nonfree)' -or $ffmpegVersion -notmatch '--enable-shared') {
    throw 'FFmpeg e ffprobe devem vir do mesmo build compartilhado LGPL.'
}
Confirm-Output 'codificador MP3' (Invoke-CheckedCommand $ffmpeg.FullName @('-hide_banner', '-encoders')) '\blibmp3lame\b'
Confirm-Output 'yt-dlp' (Invoke-CheckedCommand $ytDlp @('--ignore-config', '--version')) '^2026\.12\.12$'
Confirm-Output 'Deno' (Invoke-CheckedCommand $deno @('--version')) '^deno 2\.9\.9(?:\s|$)'
$extractors = Invoke-CheckedCommand $ytDlp @('--ignore-config', '--list-extractors')
Confirm-Output 'extrator YouTube' $extractors '(?m)^youtube(?:\s|$)'

function Confirm-BundledEjs {
    param([string]$YtDlp, [string]$Deno)
    $ErrorActionPreference = 'Continue'
    # A URL de arquivo é deliberadamente rejeitada, sem acessar a rede.
    $diagnostic = & $YtDlp --ignore-config --verbose --simulate --js-runtimes "deno:${Deno}" -- 'file:///youfy-setup-check' 2>&1
    if ($LASTEXITCODE -ne 1) { throw 'Resultado inesperado no diagnóstico offline do yt-dlp.' }
    $text = $diagnostic -join [Environment]::NewLine
    Confirm-Output 'EJS empacotado' $text 'Optional libraries:[^\r\n]*yt_dlp_ejs-'
    Confirm-Output 'Deno no yt-dlp' $text 'JS runtimes:[^\r\n]*deno-2\.9\.9'
}

Confirm-BundledEjs $ytDlp $deno

Push-Location $projectRoot
try {
    Invoke-CheckedCommand 'npm.cmd' @('ci', '--dry-run', '--offline', '--ignore-scripts', '--no-audit', '--cache', '.local/npm-cache') | Out-Null
    Push-Location 'backend'
    try {
        $mavenVersion = Invoke-CheckedCommand '.\mvnw.cmd' @('--version')
        Confirm-Output 'Maven Wrapper' $mavenVersion 'Apache Maven 3\.9\.16\b'
        Confirm-Output 'Java do Maven' $mavenVersion 'Java version: 21(?:\.|\s|,)'
        $tree = Invoke-CheckedCommand '.\mvnw.cmd' @('-B', 'dependency:tree')
        Confirm-Output 'Spring Boot' $tree 'org\.springframework\.boot:spring-boot-starter:jar:4\.2\.0:'
        Confirm-Output 'JUnit Jupiter' $tree 'org\.junit\.jupiter:junit-jupiter:jar:5\.14\.'
        Confirm-Output 'JUnit Platform' $tree 'org\.junit\.platform:junit-platform-engine:jar:1\.14\.'
        Confirm-Output 'Mockito' $tree 'org\.mockito:mockito-core:jar:5\.'
        if ($tree -match 'org\.junit\.(?:jupiter|platform):[^:]+:jar:6\.') {
            throw 'JUnit 6 apareceu na árvore de dependências.'
        }
    } finally {
        Pop-Location
    }
} finally {
    Pop-Location
}

Write-Output 'Ambiente, dependências e ferramentas de mídia verificados.'

