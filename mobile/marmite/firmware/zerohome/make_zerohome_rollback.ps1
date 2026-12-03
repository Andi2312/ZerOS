<#
.SYNOPSIS
  Build the rollback zip for the ZerOS I beta3 home patch.

.DESCRIPTION
  The rollback zip has no payload: it only deletes Lawnchair, its permission
  files and the recents overlay from /system. It is a safety net for testing,
  not a release artifact, so it is written outside the dist folder by
  default.

.EXAMPLE
  .\make_zerohome_rollback.ps1
#>
param(
    [string]$Version = '1.0-beta3',
    [string]$Out = ''
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

if (-not $Out) {
    $Out = Join-Path 'C:\work\zos\beta3' ("ZerOS-I-{0}-marmite-home-rollback.zip" -f $Version)
}

$dist = Split-Path -Parent $Out
if (-not (Test-Path $dist)) { New-Item -ItemType Directory $dist | Out-Null }
if (Test-Path -LiteralPath $Out) { Remove-Item -LiteralPath $Out -Force }

$zip = [IO.Compression.ZipFile]::Open($Out, [IO.Compression.ZipArchiveMode]::Create)
try {
    $add = {
        param($zip, $name, $src, $mode)
        $entry = $zip.CreateEntry($name, [IO.Compression.CompressionLevel]::Optimal)
        $entry.ExternalAttributes = $mode -shl 16
        $o = $entry.Open()
        $i = [IO.File]::OpenRead($src)
        try { $i.CopyTo($o) } finally { $i.Dispose(); $o.Dispose() }
    }

    # 0644 = 0x81A4, 0755 = 0x81ED
    & $add $zip 'META-INF/com/google/android/updater-script' (Join-Path $here 'rollback\META-INF\com\google\android\updater-script') 33188
    & $add $zip 'META-INF/com/google/android/update-binary'  (Join-Path $here 'rollback\META-INF\com\google\android\update-binary')  33261
}
finally {
    $zip.Dispose()
}

Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, (Get-Item -LiteralPath $Out).Length)
