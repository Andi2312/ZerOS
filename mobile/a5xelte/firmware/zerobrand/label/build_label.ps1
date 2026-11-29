# Build the ZerOS label overlay for LineageOS Settings.
#
# Settings shows the "LineageOS version" row (About phone -> Android version)
# with the title taken from @*lineageos.platform:string/lineage_version. This
# static RRO replaces that string with "Версия ZerOS" without touching any
# system image: it lives in /system/product/overlay inside the Magisk module.
#
# Build in an ASCII-only directory: apksigner cannot open Cyrillic paths.
#
#   powershell -File build_label.ps1

param(
    [string]$KeysDir = 'C:\work\settings_apk\keys',
    [string]$ToolsDir = 'C:\Program Files (x86)\APK Editor Studio\tools',
    [string]$WorkDir = (Join-Path $env:TEMP 'zerobrand_label'),
    [switch]$KeepWork
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$apktool = Join-Path $ToolsDir 'apktool.jar'
$zipalign = Join-Path $ToolsDir 'zipalign.exe'
$apksigner = Join-Path $ToolsDir 'apksigner.jar'

$need = @(
    $apktool, $zipalign, $apksigner,
    (Join-Path $KeysDir 'platform.pk8'),
    (Join-Path $KeysDir 'platform.x509.pem')
)
foreach ($f in $need) { if (-not (Test-Path $f)) { throw "missing: $f" } }

$apktoolYml = @'
!!brut.androlib.meta.MetaInfo
apkFileName: ZerOSLabel.apk
compressionType: false
doNotCompress:
- resources.arsc
isFrameworkApk: false
packageInfo: null
sdkInfo:
  minSdkVersion: '29'
  targetSdkVersion: '29'
sharedLibrary: false
sparseResources: false
usesFramework:
  ids:
  - 1
version: 2.7.0
versionInfo:
  versionCode: '1'
  versionName: '1.0'
'@

if (Test-Path $WorkDir) { Remove-Item $WorkDir -Recurse -Force }
New-Item -ItemType Directory -Force -Path $WorkDir | Out-Null

try {
    Copy-Item (Join-Path $here '*') $WorkDir -Recurse -Force -Exclude '*.apk'
    ($apktoolYml) | Set-Content (Join-Path $WorkDir 'apktool.yml') -Encoding ASCII

    Push-Location $WorkDir
    try {
        & java -jar $apktool b . -o unsigned.apk
        if ($LASTEXITCODE -ne 0) { throw 'apktool build failed' }

        & $zipalign -f -p 4 unsigned.apk aligned.apk
        if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

        & java -jar $apksigner sign `
            --key (Join-Path $KeysDir 'platform.pk8') `
            --cert (Join-Path $KeysDir 'platform.x509.pem') `
            --min-sdk-version 29 --v1-signing-enabled true --v2-signing-enabled true `
            --out signed.apk aligned.apk
        if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }

        & java -jar $apksigner verify --print-certs signed.apk | Select-Object -First 2

        Copy-Item signed.apk (Join-Path $here 'ZerOSLabel.apk') -Force
    } finally { Pop-Location }

    Get-Item (Join-Path $here 'ZerOSLabel.apk') | Select-Object Name, Length, LastWriteTime
} finally {
    if (-not $KeepWork) { Remove-Item $WorkDir -Recurse -Force -ErrorAction SilentlyContinue }
}
