<#
.SYNOPSIS
  Build a ZerOS I delta (in-OS) update zip for Wileyfox Swift 2 (marmite).

.DESCRIPTION
  A delta package carries only the ZerOS parts that changed - our apps,
  the theme overlays and the patched files that live in /system - and is
  applied by the ZerOS Updater straight from the running system (no
  recovery). After copying everything the phone reboots, just like a real
  OTA.

  Layout of the archive:

    manifest.json   - version, build date, package type, overlay list
    apk/            - our apps, installed with `pm install -r`
    overlay/        - RRO overlays, installed and enabled
    system/         - files copied into /system (patched Settings, ...)
    README.txt      - human readable note

.EXAMPLE
  .\make_delta_zip.ps1 -Version 1.2 -ApkDir G:\kirpich\zeroc-dist
#>
param(
    [string]$Version = '1.2',
    [Parameter(Mandatory = $true)][string]$ApkDir,
    [string]$OverlayDir = '',
    [string]$SystemDir = '',
    [string]$Out = ''
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

if (-not $Out) {
    $Out = Join-Path $here ("dist\ZerOS-I-{0}-marmite-delta.zip" -f $Version)
}

$stage = Join-Path ([IO.Path]::GetTempPath()) ('zerodelta-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $stage | Out-Null
New-Item -ItemType Directory (Join-Path $stage 'apk') | Out-Null

try {
    # ---- our apps ---------------------------------------------------------
    $apkItems = @()
    if ($ApkDir -and (Test-Path -LiteralPath $ApkDir)) {
        Get-ChildItem -LiteralPath $ApkDir -Filter 'ZerOS*.apk' | Sort-Object Name | ForEach-Object {
            Copy-Item -LiteralPath $_.FullName (Join-Path $stage ('apk\' + $_.Name))
            $apkItems += $_.Name
        }
    }

    # ---- overlays (optional) ---------------------------------------------
    $overlayItems = @()
    $overlayNames = @()
    if ($OverlayDir -and (Test-Path -LiteralPath $OverlayDir)) {
        $aapt2 = 'G:\Android-sdk\build-tools\37.0.0\aapt2.exe'
        New-Item -ItemType Directory (Join-Path $stage 'overlay') | Out-Null
        Get-ChildItem -LiteralPath $OverlayDir -Filter '*.apk' | Sort-Object Name | ForEach-Object {
            Copy-Item -LiteralPath $_.FullName (Join-Path $stage ('overlay\' + $_.Name))
            $overlayItems += $_.Name
            # real package name of the overlay (RRO), needed by `cmd overlay enable`
            $pkg = ''
            if (Test-Path -LiteralPath $aapt2) {
                $pkg = (& $aapt2 dump packagename $_.FullName 2>$null | Select-Object -First 1)
                if ($pkg) { $pkg = $pkg.Trim() }
            }
            if (-not $pkg) { $pkg = [IO.Path]::GetFileNameWithoutExtension($_.Name) }
            $overlayNames += $pkg
        }
    }

    # ---- /system files (optional) ----------------------------------------
    if ($SystemDir -and (Test-Path -LiteralPath $SystemDir)) {
        $dst = Join-Path $stage 'system'
        Copy-Item -LiteralPath $SystemDir -Destination $dst -Recurse -Force
    }

    # ---- manifest ---------------------------------------------------------
    $manifest = [ordered]@{
        name      = 'ZerOS'
        version   = $Version
        device    = 'marmite'
        type      = 'delta'
        generated = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
        apks      = $apkItems
        overlays  = $overlayNames
    }
    $manifestPath = Join-Path $stage 'manifest.json'
    [IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json -Depth 5),
        (New-Object Text.UTF8Encoding($false)))

    $readme = @"
ZerOS I $Version - delta update (marmite)
Generated: $($manifest.generated)

Applied by the ZerOS Updater from the running system:
  apk/     -> installed with pm install -r
  overlay/ -> installed and enabled
  system/  -> copied into /system
The phone reboots when done.
"@
    [IO.File]::WriteAllText((Join-Path $stage 'README.txt'), $readme,
        (New-Object Text.UTF8Encoding($false)))

    $dist = Split-Path -Parent $Out
    if (-not (Test-Path $dist)) { New-Item -ItemType Directory $dist | Out-Null }
    if (Test-Path -LiteralPath $Out) { Remove-Item -LiteralPath $Out -Force }

    $zip = [IO.Compression.ZipFile]::Open($Out, [IO.Compression.ZipArchiveMode]::Create)
    try {
        Push-Location $stage
        try {
            Get-ChildItem -Recurse -File | ForEach-Object {
                $rel = $_.FullName.Substring($stage.Length + 1).Replace('\', '/')
                [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                    $zip, $_.FullName, $rel, [IO.Compression.CompressionLevel]::Optimal)
            }
        }
        finally { Pop-Location }
    }
    finally { $zip.Dispose() }

    $size = (Get-Item -LiteralPath $Out).Length
    Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, $size)
    Write-Host ("APKs: {0}" -f ($apkItems -join ', '))
    if ($overlayNames.Count) { Write-Host ("Overlays: {0}" -f ($overlayNames -join ', ')) }
}
finally {
    Remove-Item -LiteralPath $stage -Recurse -Force -ErrorAction SilentlyContinue
}
