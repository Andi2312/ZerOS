<#
.SYNOPSIS
  One-button ZerOS I release build for marmite (Wileyfox Swift 2).

.DESCRIPTION
  Builds the whole release in one go, without a phone:

    1. zeroapps\build.ps1   -> rebuild + sign the ZeroUI apps into dist\
    2. bake_system.sh (WSL) -> swap the apps / patched Settings / whitelists /
                               build.prop into the base system image and shrink it
    3. make_full_zip.ps1    -> pack system + boot + vendor + profiles into the
                               TWRP zip under dist\

  The system image is baked from the previous release image (system-<old>.img)
  by replacing only the ZerOS payload, so the base LineageOS 17.1 stays intact.
  boot.img and vendor.img are reused unchanged (1.2 changes nothing there).

  Everything runs offline. The image bake uses WSL (losetup / e2fsck /
  resize2fs / python3 for the security.selinux xattr); the base image is copied
  into the WSL file system first, so no phone and no drvfs loop tricks needed.

.EXAMPLE
  .\build_all.ps1
  .\build_all.ps1 -Version 1.2 -BaseImage G:\work\zos11\image\system-1.1.img
  .\build_all.ps1 -RebuildSettings
  .\build_all.ps1 -SkipApps -SkipZip
#>
param(
    [string]$Version = '1.2',
    [string]$BaseImage = 'G:\work\zos11\image\system-1.1.img',
    [string]$BootImg   = 'G:\work\zos11\image\boot.img',
    [string]$VendorImg = 'G:\work\zos11\image\vendor.img',
    [string]$ImageDir  = 'G:\work\zos12\image',
    [string]$ApkDir    = '',
    [string]$SettingsApk = '',
    [switch]$RebuildSettings,
    [switch]$SkipApps,
    [switch]$SkipImage,
    [switch]$SkipZip
)

# Native tools (wsl, java, gradle, 7z) write to stderr; with 'Stop' Windows
# PowerShell 5.1 turns that into a terminating error for the whole build. Rely
# on exit codes instead (every step below checks $LASTEXITCODE and throws).
$ErrorActionPreference = 'Continue'
$here    = Split-Path -Parent $MyInvocation.MyCommand.Path          # ...\marmite\firmware
$marmite = Split-Path -Parent $here                                 # ...\marmite

if (-not $ApkDir)      { $ApkDir      = Join-Path $marmite 'zeroapps\dist' }
if (-not $SettingsApk) { $SettingsApk = Join-Path $here 'zerosettings\dist\Settings.apk' }

$SetupWl = Join-Path $here 'zerohome\privapp-permissions-zerosetup.xml'
$UpdWl   = Join-Path $here 'zeroupdater\privapp-permissions-zeroupdater.xml'
$OutImg  = Join-Path $ImageDir ("system-$Version.img")

function Win2Wsl([string]$p) {
    $p = $p.Replace('\', '/')
    if ($p -match '^([A-Za-z]):/(.*)$') { return "/mnt/$($matches[1].ToLower())/$($matches[2])" }
    return $p
}
function Say([string]$t) { Write-Host ("==> " + $t) }

# --- 1. APKs ---------------------------------------------------------------
if (-not $SkipApps) {
    Say "building ZeroUI apps"
    & (Join-Path $marmite 'zeroapps\build.ps1')
    if ($LASTEXITCODE) { throw 'zeroapps build failed' }
} else {
    Say "skipping app build (-SkipApps)"
}
foreach ($f in 'ZerOSAbout.apk','ZerOSBattery.apk','ZerOSThemes.apk','ZerOSSetup.apk','ZerOSUpdater.apk') {
    $p = Join-Path $ApkDir $f
    if (-not (Test-Path $p)) { throw "missing APK: $p" }
}

# --- 1b. optional Settings rebuild ----------------------------------------
if ($RebuildSettings) {
    Say "rebuilding the patched Settings.apk"
    $stock = Join-Path $here 'zerosettings\dist\Settings-stock.apk'
    if (-not (Test-Path $stock)) { throw "missing stock Settings: $stock" }
    & (Join-Path $here 'zerosettings\build.ps1') -Apk $stock
    if ($LASTEXITCODE) { throw 'zerosettings build failed' }
    $SettingsApk = Join-Path $here 'zerosettings\dist\Settings.apk'
}
if (-not (Test-Path $SettingsApk)) { throw "missing Settings.apk: $SettingsApk" }

# --- 2. bake the system image (WSL, no phone) ------------------------------
if (-not $SkipImage) {
    $wsl = (Get-Command wsl -ErrorAction SilentlyContinue).Source
    if (-not $wsl) { $wsl = "$env:SystemRoot\System32\wsl.exe" }
    $bake = Join-Path $here 'bake_system.sh'
    foreach ($f in $BaseImage, $BootImg, $VendorImg) {
        if (-not (Test-Path $f)) { throw "missing image: $f" }
    }
    Say "baking $OutImg (WSL)"
    $bakeArgs = @(
        '-e','bash', (Win2Wsl $bake),
        '--base', (Win2Wsl $BaseImage),
        '--out', (Win2Wsl $OutImg),
        '--apkdir', (Win2Wsl $ApkDir),
        '--version', $Version,
        '--settings', (Win2Wsl $SettingsApk),
        '--setup-whitelist', (Win2Wsl $SetupWl),
        '--updater-whitelist', (Win2Wsl $UpdWl)
    )
    & $wsl @bakeArgs
    if ($LASTEXITCODE) { throw "bake_system.sh failed with $LASTEXITCODE" }
    $imgItem = Get-Item $OutImg
    Say ("system image: {0} ({1:N0} bytes, md5 {2})" -f $OutImg, $imgItem.Length,
         (Get-FileHash $OutImg -Algorithm MD5).Hash.ToLower())
} else {
    Say "skipping image bake (-SkipImage)"
    if (-not (Test-Path $OutImg)) { throw "image not found: $OutImg" }
}

# --- 3. pack the full TWRP zip --------------------------------------------
if (-not $SkipZip) {
    Say "packing the full zip"
    & (Join-Path $here 'make_full_zip.ps1') `
        -SystemImg $OutImg -BootImg $BootImg -VendorImg $VendorImg -Version $Version
    if ($LASTEXITCODE) { throw 'make_full_zip.ps1 failed' }
    $zip = Join-Path $here ("dist\ZerOS-I-{0}-marmite-full.zip" -f $Version)
    if (Test-Path $zip) {
        $z = Get-Item $zip
        Say ("package: {0}" -f $z.FullName)
        Say ("  size: {0:N0} bytes" -f $z.Length)
        Say ("  md5 : {0}" -f (Get-FileHash $zip -Algorithm MD5).Hash.ToLower())
    }
}

Say "done"
exit 0
