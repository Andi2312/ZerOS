<#
.SYNOPSIS
  Build ZerOSSetup.apk, the one-shot seed of the ZerOS default settings.

.DESCRIPTION
  aapt2 link -> javac (Java 8 bytecode) -> d8 -> classes.dex packed into the
  apk -> zipalign -> apksigner with the platform key. The app is
  platform-signed and also whitelisted in privapp-permissions-zerosetup.xml
  (marmite runs with ro.control_privapp_permissions=enforce), which gives it
  WRITE_SECURE_SETTINGS. See src/org/zeroc/setup/BootReceiver.java.

  Builds in an ASCII-only temporary directory: apksigner cannot open Cyrillic
  paths.

.EXAMPLE
  powershell -File build_app.ps1
#>
param(
    [string]$PlatformDir = 'G:\Android-sdk\platforms\android-36',
    [string]$BuildTools = 'G:\Android-sdk\build-tools\37.0.0',
    [string]$KeysDir = 'C:\work\settings_apk\keys',
    [string]$Out = ''
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$root = Split-Path -Parent $here

$aapt2 = Join-Path $BuildTools 'aapt2.exe'
$d8 = Join-Path $BuildTools 'd8.bat'
$zipalign = Join-Path $BuildTools 'zipalign.exe'
$apksigner = Join-Path $BuildTools 'apksigner.bat'
$androidJar = Join-Path $PlatformDir 'android.jar'
$pk8 = Join-Path $KeysDir 'platform.pk8'
$pem = Join-Path $KeysDir 'platform.x509.pem'

foreach ($p in ($aapt2, $d8, $zipalign, $apksigner, $androidJar, $pk8, $pem)) {
    if (-not (Test-Path -LiteralPath $p)) { throw "missing $p" }
}

if (-not $Out) { $Out = Join-Path $root 'ZerOSSetup.apk' }

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$work = Join-Path ([IO.Path]::GetTempPath()) ('zerosetup-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $work | Out-Null

try {
    $base = Join-Path $work 'base.apk'
    $aligned = Join-Path $work 'aligned.apk'
    $classes = Join-Path $work 'classes'
    $dexdir = Join-Path $work 'dex'
    New-Item -ItemType Directory $classes | Out-Null
    New-Item -ItemType Directory $dexdir | Out-Null

    & $aapt2 link -o $base -I $androidJar --manifest (Join-Path $here 'AndroidManifest.xml') `
        --min-sdk-version 29 --target-sdk-version 29 2>&1 | Out-String -Width 120
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

    $sources = Get-ChildItem (Join-Path $here 'src') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
    & javac -source 8 -target 8 -Xlint:-options -classpath $androidJar -d $classes $sources 2>&1 | Out-String -Width 120
    if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

    $classFiles = Get-ChildItem $classes -Recurse -Filter *.class | ForEach-Object { $_.FullName }
    & $d8 --lib $androidJar --min-api 29 --output $dexdir $classFiles 2>&1 | Out-String -Width 120
    if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

    $zip = [IO.Compression.ZipFile]::Open($base, [IO.Compression.ZipArchiveMode]::Update)
    try {
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, (Join-Path $dexdir 'classes.dex'), 'classes.dex',
            [IO.Compression.CompressionLevel]::Optimal) | Out-Null
    }
    finally { $zip.Dispose() }

    & $zipalign -f -p 4 $base $aligned 2>&1 | Out-String -Width 120
    if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

    & $apksigner sign --key $pk8 --cert $pem --min-sdk-version 29 `
        --v1-signing-enabled true --v2-signing-enabled true --v4-signing-enabled false `
        --out $Out $aligned 2>&1 | Out-String -Width 120
    if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }

    & $apksigner verify --print-certs $Out 2>&1 | Select-Object -First 2 | Out-String -Width 120
    Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, (Get-Item -LiteralPath $Out).Length)
}
finally {
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
}
