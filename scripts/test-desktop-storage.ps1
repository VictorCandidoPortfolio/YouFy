$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$media = Join-Path $project '.local\media'
$testRoot = Join-Path $project ('.local\storage-fixture-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $testRoot | Out-Null
$ffmpeg = @(Get-ChildItem (Join-Path $media 'ffmpeg') -Filter ffmpeg.exe -Recurse)
if ($ffmpeg.Count -ne 1) { throw 'Instale as ferramentas de mídia com scripts/verify-setup.ps1 -DownloadMedia.' }
New-Item -ItemType Junction -Path (Join-Path $testRoot 'ffmpeg') -Target (Join-Path $media 'ffmpeg') | Out-Null
Add-Type -Path (Join-Path $project 'electron/tests/storage-media-fixture.cs') -OutputType ConsoleApplication `
  -OutputAssembly (Join-Path $testRoot 'yt-dlp.exe')
& $ffmpeg[0].FullName -nostdin -v error -f lavfi -i 'sine=frequency=440:duration=2' (Join-Path $testRoot 'sample.wav')
if ($LASTEXITCODE) { exit $LASTEXITCODE }
Add-Type -AssemblyName System.Drawing
$cover = New-Object System.Drawing.Bitmap 16, 12
try { $cover.Save((Join-Path $testRoot 'cover.png'), [System.Drawing.Imaging.ImageFormat]::Png) }
finally { $cover.Dispose() }
$env:YOUFY_STORAGE_FFPROBE = Join-Path $ffmpeg[0].DirectoryName 'ffprobe.exe'
$env:YOUFY_STORAGE_FIXTURE = $testRoot
$electron = Join-Path $project 'node_modules\electron\dist\electron.exe'
$test = Join-Path $project 'electron\tests\storage-desktop.cjs'
foreach ($execution in @('initial','reopen')) {
    $env:YOUFY_STORAGE_REOPEN = if ($execution -eq 'reopen') { '1' } else { '0' }
    $stdout = Join-Path $testRoot ($execution + '-stdout.log')
    $stderr = Join-Path $testRoot ($execution + '-stderr.log')
    $run = Start-Process -FilePath $electron -ArgumentList ('"' + $test + '"') -WorkingDirectory $project -PassThru -Wait `
      -WindowStyle Hidden -RedirectStandardOutput $stdout -RedirectStandardError $stderr
    Get-Content -Encoding utf8 -LiteralPath $stdout, $stderr
    if ($run.ExitCode) { exit $run.ExitCode }
}
