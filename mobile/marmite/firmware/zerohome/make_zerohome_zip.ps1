<#
.SYNOPSIS
  Build the ZerOS I beta3 TWRP patch zip: system Lawnchair + QuickStep recents
  + first-boot defaults (settings, profiles, QS tiles, permissions).

.DESCRIPTION
  Packs the artifacts produced by build_zerohome.py together with the
  installer from META-INF into one flashable zip. The installer writes the
  files straight into the /system partition; nothing is checked after the
  write.

.EXAMPLE
  .\build_zerohome.py
  .\make_zerohome_zip.ps1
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
    $Out = Join-Path (Join-Path (Split-Path -Parent $here) 'dist') ("ZerOS-I-{0}-marmite-home-patch.zip" -f $Version)
}

$items = [ordered]@{
    'system/priv-app/Lawnchair/Lawnchair.apk'                  = Join-Path $here 'Lawnchair.apk'
    'system/etc/permissions/privapp-permissions-lawnchair.xml' = Join-Path $here 'privapp-permissions-lawnchair.xml'
    'system/etc/permissions/privapp-permissions-zerosetup.xml' = Join-Path $here 'privapp-permissions-zerosetup.xml'
    'system/etc/sysconfig/lawnchair-hiddenapi-package-whitelist.xml' = Join-Path $here 'lawnchair-hiddenapi-package-whitelist.xml'
    'system/etc/default-permissions/default-permissions-lawnchair.xml' = Join-Path $here 'default-permissions-lawnchair.xml'
    'system/priv-app/ZerOSSetup/ZerOSSetup.apk'                = Join-Path $here 'ZerOSSetup.apk'
    'system/product/overlay/ZerOSRecents.apk'                  = Join-Path $here 'ZerOSRecents.apk'
    'system/product/overlay/ZerOSQs.apk'                       = Join-Path $here 'ZerOSQs.apk'
    'profiles.xml'                                             = Join-Path $here 'profiles.xml'
}

foreach ($key in $items.Keys) {
    if (-not (Test-Path -LiteralPath $items[$key])) {
        throw "missing $($items[$key]) - build it first"
    }
}

$stage = Join-Path ([IO.Path]::GetTempPath()) ('zerohome-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $stage | Out-Null

try {
    $sums = foreach ($key in $items.Keys) {
        $h = (Get-FileHash -LiteralPath $items[$key] -Algorithm MD5).Hash.ToLower()
        "$h  $key"
    }
    $md5 = Join-Path $stage 'md5sums.txt'
    [IO.File]::WriteAllText($md5, (($sums -join "`n") + "`n"), (New-Object Text.UTF8Encoding($false)))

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
        & $add $zip 'META-INF/com/google/android/updater-script' (Join-Path $here 'META-INF\com\google\android\updater-script') 33188
        & $add $zip 'META-INF/com/google/android/update-binary'  (Join-Path $here 'META-INF\com\google\android\update-binary')  33261
        & $add $zip 'README.txt'                                 (Join-Path $here 'README.txt')                                33188
        & $add $zip 'md5sums.txt'                                $md5                                                          33188
        foreach ($key in $items.Keys) {
            & $add $zip $key $items[$key] 33188
        }
    }
    finally {
        $zip.Dispose()
    }

    $size = (Get-Item -LiteralPath $Out).Length
    Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, $size)
}
finally {
    Remove-Item -LiteralPath $stage -Recurse -Force -ErrorAction SilentlyContinue
}
