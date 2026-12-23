[CmdletBinding()]
param([Parameter(Mandatory)][string]$Jar, [Parameter(Mandatory)][string]$Notices, [Parameter(Mandatory)][string]$Cache)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$backend = Join-Path $Notices 'backend'
New-Item -ItemType Directory -Path $backend | Out-Null

$archive = [IO.Compression.ZipFile]::OpenRead($Jar)
try {
    $libraries = @($archive.Entries | Where-Object FullName -Like 'BOOT-INF/lib/*.jar')
    $libraries.Name | Set-Content -LiteralPath (Join-Path $backend 'libraries.txt') -Encoding UTF8
    foreach ($library in $libraries) {
        $storage = [IO.MemoryStream]::new()
        $stream = $library.Open()
        try { $stream.CopyTo($storage) } finally { $stream.Dispose() }
        $storage.Position = 0
        $dependency = [IO.Compression.ZipArchive]::new($storage, 'Read')
        try {
            $index = 0
            foreach ($entry in $dependency.Entries) {
                if ($entry.Length -gt 0 -and $entry.Name -match '^(LICENSE|NOTICE|COPYING)(?:[_.-].*)?$') {
                    $folder = Join-Path $backend $library.Name
                    New-Item -ItemType Directory -Path $folder -Force | Out-Null
                    $name = "$index-$($entry.Name)"
                    [IO.Compression.ZipFileExtensions]::ExtractToFile($entry, (Join-Path $folder $name))
                    $index++
                }
            }
        } finally { $dependency.Dispose(); $storage.Dispose() }
    }
} finally { $archive.Dispose() }

$texts = @{
    'yt-dlp-LICENSE.txt' = 'https://raw.githubusercontent.com/yt-dlp/yt-dlp/2026.12.12/LICENSE'
    'Deno-LICENSE.txt' = 'https://raw.githubusercontent.com/denoland/deno/v2.9.9/LICENSE.md'
}
foreach ($item in $texts.GetEnumerator()) {
    $file = Join-Path $Cache $item.Key
    if (-not (Test-Path -LiteralPath $file)) {
        $partial = $file + '.partial'
        & curl.exe -fLsS --max-time 60 -o $partial $item.Value
        if ($LASTEXITCODE -ne 0) { throw "Aviso indisponivel: $($item.Value)" }
        Move-Item -LiteralPath $partial -Destination $file
    }
    Copy-Item -LiteralPath $file -Destination $Notices
}
