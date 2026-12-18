<#
.SYNOPSIS
  Build the full ZerOS I TWRP zip for Wileyfox Swift 2 (marmite).

.DESCRIPTION
  The zip installs the whole OS: boot, vendor and system images are written
  to their partitions. Images are raw (as dumped from the device or taken
  from the LineageOS 17.1 zip), deflated inside the zip; TWRP's unzip
  streams them straight to the block devices (see full/update-binary).

  profiles.xml (the LineageOS system profiles of the user) is packed next to
  the images: the installer copies it to /data/system on a wiped data
  partition, because it lives in user data and is not part of system.img.

  ZerOSSetup.apk travels in the archive too: the installer replaces the copy
  inside system.img, so the dark-theme retry is present even in an older image.

  Magisk.apk (the manager app) is optional. The boot image of Beta 4 is already
  Magisk-patched (ZerOS Lab needs root for fonts, the boot animation, the accent
  overlay and the icon pack); packing the app lets the installer drop it into
  /system/app, so the root prompt still exists after a data wipe.

  md5sums.txt is generated here and packed next to the images as a reference
  for checking a downloaded zip; the installer only requires it to be present.

.EXAMPLE
  .\make_full_zip.ps1 -SystemImg C:\work\zos\system.img `
                      -BootImg   C:\work\zos\boot.img `
                      -VendorImg C:\work\zos\vendor.img
#>
param(
    [Parameter(Mandatory = $true)][string]$SystemImg,
    [Parameter(Mandatory = $true)][string]$BootImg,
    [Parameter(Mandatory = $true)][string]$VendorImg,
    [string]$ProfilesXml = '',
    [string]$ZerOSLabApk = '',
    [string]$ZerOSShapeApk = '',
    [string]$ZerOSSetupApk = '',
    [string]$SetupPermissionsXml = '',
    [string]$LabPermissionsXml = '',
    [string]$MagiskApk = '',
    # ZerOS 1.1: patched Settings (About/Battery point to ZerOSAbout, «ZerOS
    # Themes» item), the Themes app, the About/Battery app and the three Polish
    # theme overlays. Optional: skipped when the file is absent.
    [string]$SettingsApk = '',
    [string]$ThemesApk = '',
    [string]$AboutApk = '',
    [string]$PolishAndroidApk = '',
    [string]$PolishSystemUiApk = '',
    [string]$PolishSettingsApk = '',
    [string]$Version = '1.0',
    [string]$Out = ''
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$sevenZip = 'C:\Program Files (x86)\AOMEI Partition Assistant\7z.exe'

if (-not $ProfilesXml) { $ProfilesXml = Join-Path $here 'zerohome\profiles.xml' }
if (-not $ZerOSShapeApk) { $ZerOSShapeApk = Join-Path $here 'zerobrand\theme\ZerOSShape.apk' }
if (-not $ZerOSSetupApk) { $ZerOSSetupApk = Join-Path $here 'zerohome\ZerOSSetup.apk' }
if (-not $SetupPermissionsXml) { $SetupPermissionsXml = Join-Path $here 'zerohome\privapp-permissions-zerosetup.xml' }
if (-not $LabPermissionsXml) { $LabPermissionsXml = Join-Path $here 'zerolab\privapp-permissions-zerolab.xml' }
if (-not $SettingsApk) { $SettingsApk = Join-Path $here 'zerosettings\dist\Settings.apk' }
if (-not $ThemesApk) { $ThemesApk = Join-Path $here 'zerothemes\dist\ZerOSThemes.apk' }
if (-not $AboutApk) { $AboutApk = Join-Path $here 'zerocabout\dist\ZerOSAbout.apk' }
if (-not $PolishAndroidApk) { $PolishAndroidApk = Join-Path $here 'zerothemes\dist\ZerOSPolish.apk' }
if (-not $PolishSystemUiApk) { $PolishSystemUiApk = Join-Path $here 'zerothemes\dist\ZerOSPolishSys.apk' }
if (-not $PolishSettingsApk) { $PolishSettingsApk = Join-Path $here 'zerothemes\dist\ZerOSPolishSettings.apk' }

if (-not $Out) {
    $Out = Join-Path $here ("dist\ZerOS-I-{0}-marmite-full.zip" -f $Version)
}
foreach ($f in @($SystemImg, $BootImg, $VendorImg, $ProfilesXml, $ZerOSSetupApk, $SetupPermissionsXml, $LabPermissionsXml)) {
    if (-not (Test-Path -LiteralPath $f)) { throw "missing $f" }
}
if ($ZerOSLabApk -and -not (Test-Path -LiteralPath $ZerOSLabApk)) {
    throw "missing $ZerOSLabApk"
}
if ($MagiskApk -and -not (Test-Path -LiteralPath $MagiskApk)) {
    throw "missing $MagiskApk"
}
if (-not (Test-Path -LiteralPath $ZerOSShapeApk)) { throw "missing $ZerOSShapeApk" }
if (-not (Test-Path -LiteralPath $sevenZip)) { throw "missing 7z: $sevenZip" }

$stage = Join-Path ([IO.Path]::GetTempPath()) ('zerofull-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $stage | Out-Null

try {
    Copy-Item -LiteralPath (Join-Path $here 'full\README.txt') (Join-Path $stage 'README.txt')
    $meta = Join-Path $stage 'META-INF\com\google\android'
    New-Item -ItemType Directory -Force $meta | Out-Null
    Copy-Item -LiteralPath (Join-Path $here 'full\META-INF\com\google\android\update-binary')  $meta
    Copy-Item -LiteralPath (Join-Path $here 'full\META-INF\com\google\android\updater-script') $meta

    # Hard links instead of 3.5 GB copies when the paths are on one volume.
    $pairs = [ordered]@{
        'boot.img'     = $BootImg
        'vendor.img'   = $VendorImg
        'system.img'   = $SystemImg
        'profiles.xml' = $ProfilesXml
    }
    if ($ZerOSLabApk) { $pairs['ZerOSLab.apk'] = $ZerOSLabApk }
    $pairs['ZerOSShape.apk'] = $ZerOSShapeApk
    $pairs['ZerOSSetup.apk'] = $ZerOSSetupApk
    $pairs['privapp-permissions-zerosetup.xml'] = $SetupPermissionsXml
    $pairs['privapp-permissions-zerolab.xml'] = $LabPermissionsXml
    if ($MagiskApk) { $pairs['Magisk.apk'] = $MagiskApk }
    $sums = foreach ($name in $pairs.Keys) {
        $link = Join-Path $stage $name
        try {
            New-Item -ItemType HardLink -Path $link -Target (Resolve-Path -LiteralPath $pairs[$name]).Path -ErrorAction Stop | Out-Null
        }
        catch {
            Copy-Item -LiteralPath $pairs[$name] $link
        }
        $h = (Get-FileHash -LiteralPath $pairs[$name] -Algorithm MD5).Hash.ToLower()
        "$h  $name"
    }
    $md5 = Join-Path $stage 'md5sums.txt'
    [IO.File]::WriteAllText($md5, (($sums -join "`n") + "`n"), (New-Object Text.UTF8Encoding($false)))

    $dist = Split-Path -Parent $Out
    if (-not (Test-Path $dist)) { New-Item -ItemType Directory $dist | Out-Null }
    if (Test-Path -LiteralPath $Out) { Remove-Item -LiteralPath $Out -Force }

    Push-Location $stage
    try {
        $zipItems = @('META-INF', 'README.txt', 'md5sums.txt', 'boot.img', 'vendor.img', 'system.img', 'profiles.xml')
        if ($ZerOSLabApk) { $zipItems += 'ZerOSLab.apk' }
        $zipItems += 'ZerOSShape.apk'
        $zipItems += 'ZerOSSetup.apk'
        $zipItems += 'privapp-permissions-zerosetup.xml'
        $zipItems += 'privapp-permissions-zerolab.xml'
        if ($MagiskApk) { $zipItems += 'Magisk.apk' }
        & $sevenZip a -tzip -mx=5 -y $Out @zipItems | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "7z failed with $LASTEXITCODE" }
    }
    finally {
        Pop-Location
    }

    $size = (Get-Item -LiteralPath $Out).Length
    Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, $size)
}
finally {
    Remove-Item -LiteralPath $stage -Recurse -Force -ErrorAction SilentlyContinue
}
