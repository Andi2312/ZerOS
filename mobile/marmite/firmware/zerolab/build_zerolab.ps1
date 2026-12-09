<#
.SYNOPSIS
  Собрать ZerOSLab.apk - приложение фурри-режима.

.DESCRIPTION
  Из папки темы (mobile\themes\furry) собирается всё сразу:
    - bootanimation.zip из bootanimation.mp4 (если mp4 новее);
    - iconpack.apk  - икон-пак Lawnchair из icons\*.png;
    - accent.apk    - RRO-оверлей фиолетового акцента из theme.json;
    - ZerOSLab.apk  - само приложение с вшитыми ассетами.

  Инструменты как в ZerOSTest: aapt2 -> javac -> d8 -> zipalign -> apksigner
  с платформенным ключом. Сборка идёт в ASCII-каталоге во временной папке,
  потому что aapt2/apksigner не открывают кириллические пути.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File build_zerolab.ps1
#>
param(
    [string]$PlatformDir = 'G:\Android-sdk\platforms\android-36',
    [string]$BuildTools  = 'G:\Android-sdk\build-tools\37.0.0',
    [string]$KeysDir     = 'C:\work\settings_apk\keys',
    [string]$ThemeDir    = '',
    [string]$Out         = '',
    [string]$AccentOut   = ''
)

$ErrorActionPreference = 'Continue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path

if (-not $ThemeDir) {
    $ThemeDir = (Resolve-Path (Join-Path $here '..\..\..\themes\furry')).Path
}
if (-not $Out) { $Out = Join-Path $here 'dist\ZerOSLab.apk' }

$aapt2     = Join-Path $BuildTools 'aapt2.exe'
$d8        = Join-Path $BuildTools 'd8.bat'
$zipalign  = Join-Path $BuildTools 'zipalign.exe'
$apksigner = Join-Path $BuildTools 'apksigner.bat'
$androidJar = Join-Path $PlatformDir 'android.jar'
$pk8       = Join-Path $KeysDir 'platform.pk8'
$pem       = Join-Path $KeysDir 'platform.x509.pem'

foreach ($p in ($aapt2, $d8, $zipalign, $apksigner, $androidJar, $pk8, $pem)) {
    if (-not (Test-Path -LiteralPath $p)) { throw "missing $p" }
}

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$work = Join-Path ([IO.Path]::GetTempPath()) ('zerolab-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $work | Out-Null

function Write-Xml([string]$path, [string]$text) {
    [IO.File]::WriteAllText($path, $text, (New-Object Text.UTF8Encoding($false)))
}

function Build-Apk([string]$proj, [string]$outApk, [bool]$hasCode) {
    $name = [IO.Path]::GetFileNameWithoutExtension($outApk)
    $resZip  = Join-Path $work "$name-res.zip"
    $base    = Join-Path $work "$name-base.apk"
    $gen     = Join-Path $work "$name-gen"
    $classes = Join-Path $work "$name-classes"
    New-Item -ItemType Directory -Force $gen, $classes | Out-Null

    & $aapt2 compile --dir (Join-Path $proj 'res') -o $resZip 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed: $proj" }

    $linkArgs = @('link', '-o', $base, '-I', $androidJar,
        '--manifest', (Join-Path $proj 'AndroidManifest.xml'),
        '-R', $resZip, '--auto-add-overlay', '--java', $gen,
        '--min-sdk-version', '29', '--target-sdk-version', '29')
    & $aapt2 @linkArgs 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed: $proj" }

    if ($hasCode) {
        $sources = @(Get-ChildItem (Join-Path $proj 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName })
        $sources += @(Get-ChildItem $gen -Recurse -Filter *.java | ForEach-Object { $_.FullName })
        & javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $androidJar -d $classes $sources 2>&1 | Out-String -Width 200
        if ($LASTEXITCODE -ne 0) { throw "javac failed: $proj" }

        $dexDir = Join-Path $work "$name-dex"
        New-Item -ItemType Directory -Force $dexDir | Out-Null
        $classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName }
        $argfile = Join-Path $work "$name-classes.txt"
        [IO.File]::WriteAllLines($argfile, [string[]]$classFiles)
        & $d8 --lib $androidJar --min-api 29 --output $dexDir "@$argfile" 2>&1 | Out-Null
        if ($LASTEXITCODE -ne 0) { throw "d8 failed: $proj" }

        $zip = [IO.Compression.ZipFile]::Open($base, [IO.Compression.ZipArchiveMode]::Update)
        try {
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                $zip, (Join-Path $dexDir 'classes.dex'), 'classes.dex',
                [IO.Compression.CompressionLevel]::Optimal) | Out-Null
        } finally { $zip.Dispose() }
    }

    # aapt2 on Windows writes asset paths with a backslash in the local zip
    # header (the central directory is fine), and Android's AssetManager reads
    # those names literally: assets/furry\fonts.xml instead of assets/furry/...
    # On the device such assets are invisible. So assets are added here, after
    # the link step, with proper names.
    $assetsDir = Join-Path $proj 'assets'
    if (Test-Path $assetsDir) {
        $zip = [IO.Compression.ZipFile]::Open($base, [IO.Compression.ZipArchiveMode]::Update)
        try {
            Get-ChildItem $assetsDir -Recurse -File | ForEach-Object {
                $rel = $_.FullName.Substring($assetsDir.Length + 1).Replace('\', '/')
                [IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
                    $zip, $_.FullName, "assets/$rel",
                    [IO.Compression.CompressionLevel]::Optimal) | Out-Null
            }
        } finally { $zip.Dispose() }
    }

    $aligned = Join-Path $work "$name-aligned.apk"
    & $zipalign -f -p 4 $base $aligned 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "zipalign failed: $proj" }

    $parent = Split-Path -Parent $outApk
    if ($parent -and -not (Test-Path $parent)) { New-Item -ItemType Directory -Force $parent | Out-Null }
    & $apksigner sign --key $pk8 --cert $pem --min-sdk-version 29 `
        --v1-signing-enabled true --v2-signing-enabled true --v4-signing-enabled false `
        --out $outApk $aligned 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "apksigner failed: $proj" }
}

try {
    if (-not (Test-Path (Join-Path $ThemeDir 'theme.json'))) {
        throw "нет theme.json в $ThemeDir"
    }
    $theme = Get-Content (Join-Path $ThemeDir 'theme.json') -Raw | ConvertFrom-Json

    # 1. загрузочная анимация из mp4
    $mp4 = Join-Path $ThemeDir 'bootanimation.mp4'
    $bzip = Join-Path $ThemeDir $theme.bootanimation
    if (Test-Path $mp4) {
        if (-not (Test-Path $bzip) -or
            (Get-Item $mp4).LastWriteTime -gt (Get-Item $bzip).LastWriteTime) {
            Write-Host 'собираю bootanimation.zip из mp4...'
            & powershell -NoProfile -ExecutionPolicy Bypass -File `
                (Join-Path $here '..\zerobrand\bootanimation\make_bootanimation_from_video.ps1') `
                -Video $mp4 -Out $bzip
            if ($LASTEXITCODE -ne 0) { throw 'bootanimation failed' }
        }
    }
    if (-not (Test-Path $bzip)) { throw "нет bootanimation: $bzip" }

    # 2. икон-пак
    Write-Host 'собираю iconpack.apk...'
    $iconProj = Join-Path $work 'iconpack'
    & python (Join-Path $here 'tools\make_iconpack.py') $ThemeDir $iconProj
    if ($LASTEXITCODE -ne 0) { throw 'make_iconpack.py failed' }
    $iconApk = Join-Path $work 'iconpack.apk'
    Build-Apk $iconProj $iconApk $true

    # 3. акцентный оверлей
    Write-Host 'собираю accent.apk...'
    $accProj = Join-Path $work 'accent'
    New-Item -ItemType Directory -Force (Join-Path $accProj 'res\values') | Out-Null
    Write-Xml (Join-Path $accProj 'AndroidManifest.xml') @"
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="org.zeroc.theme.accent.furry"
    android:versionCode="1"
    android:versionName="1.0">
    <overlay android:targetPackage="android"
        android:category="android.theme.customization.accent_color"
        android:priority="100"
        android:isStatic="true" />
    <application android:hasCode="false" android:label="@string/zeroc_accent_label" />
</manifest>
"@
    Write-Xml (Join-Path $accProj 'res\values\colors.xml') @"
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="accent_device_default_dark">$($theme.accent_dark)</color>
    <color name="accent_device_default_light">$($theme.accent_light)</color>
</resources>
"@
    Write-Xml (Join-Path $accProj 'res\values\strings.xml') @"
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="zeroc_accent_label">Фурри</string>
</resources>
"@
    $accentApk = Join-Path $work 'accent.apk'
    Build-Apk $accProj $accentApk $false

    # 4. приложение с вшитыми ассетами
    Write-Host 'собираю ZerOSLab.apk...'
    $appProj = Join-Path $work 'app'
    Copy-Item (Join-Path $here 'app') $appProj -Recurse

    $assets = Join-Path $appProj 'assets\furry'
    New-Item -ItemType Directory -Force $assets | Out-Null
    Copy-Item -LiteralPath (Join-Path $ThemeDir $theme.wallpaper) -Destination (Join-Path $assets (Split-Path $theme.wallpaper -Leaf)) -Force
    Copy-Item -LiteralPath $bzip   -Destination (Join-Path $assets 'bootanimation.zip') -Force
    Copy-Item -LiteralPath $accentApk -Destination (Join-Path $assets 'accent.apk') -Force
    Copy-Item -LiteralPath $iconApk   -Destination (Join-Path $assets 'iconpack.apk') -Force
    Copy-Item -LiteralPath (Join-Path $ThemeDir 'fonts.xml') -Destination (Join-Path $assets 'fonts.xml') -Force

    $fontDir = Join-Path $appProj 'assets\font'
    New-Item -ItemType Directory -Force $fontDir | Out-Null
    Copy-Item -LiteralPath (Join-Path $ThemeDir $theme.font) -Destination (Join-Path $fontDir (Split-Path $theme.font -Leaf)) -Force

    Build-Apk $appProj $Out $true

    # Статический акцент нужен и вне Lab (в /system/product/overlay).
    if (-not $AccentOut) { $AccentOut = Join-Path $here 'dist\ZerOSAccentFurry.apk' }
    New-Item -ItemType Directory -Force (Split-Path -Parent $AccentOut) | Out-Null
    Copy-Item -LiteralPath $accentApk -Destination $AccentOut -Force

    & $apksigner verify --print-certs $Out 2>&1 | Select-Object -First 2 | Out-String -Width 200
    Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, (Get-Item -LiteralPath $Out).Length)
}
finally {
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
}
