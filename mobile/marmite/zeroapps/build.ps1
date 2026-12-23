<#
.SYNOPSIS
  Build and sign every ZeroUI app (ZerOS in-house screens).

.DESCRIPTION
  One Gradle project, five application modules (:about, :battery, :themes,
  :setup, :updater). Each release APK is built unsigned, then zipaligned and
  signed with the AOSP platform key, so the apps keep their signature
  permissions. Output goes to dist\ as ZerOSAbout.apk, ZerOSBattery.apk,
  ZerOSThemes.apk, ZerOSSetup.apk, ZerOSUpdater.apk.

  The project lives under an ASCII path, so unlike the old firmware\*\build.ps1
  scripts nothing has to be copied to %TEMP%.

.EXAMPLE
  .\build.ps1
  .\build.ps1 -Sdk G:\Android-sdk -KeysDir C:\work\settings_apk\keys
  .\build.ps1 -Modules about,updater
#>
param(
    [string]$Sdk = 'G:\Android-sdk',
    [string]$KeysDir = 'C:\work\settings_apk\keys',
    [string]$Out = '',
    [string[]]$Modules = @('about', 'battery', 'themes', 'setup', 'updater')
)

# Native tools (java, gradle, aapt2) write to stderr; with 'Stop' PowerShell
# turns that into a terminating error, so rely on exit codes instead.
$ErrorActionPreference = 'Continue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
if (-not $Out) { $Out = Join-Path $here 'dist' }
$Out = [IO.Path]::GetFullPath($Out)

# module -> output apk name
$Names = @{
    'about'   = 'ZerOSAbout.apk'
    'battery' = 'ZerOSBattery.apk'
    'themes'  = 'ZerOSThemes.apk'
    'setup'   = 'ZerOSSetup.apk'
    'updater' = 'ZerOSUpdater.apk'
}
foreach ($m in $Modules) {
    if (-not $Names.ContainsKey($m)) { throw "unknown module: $m" }
}

if (-not (Test-Path $Sdk)) { throw "no SDK at $Sdk" }
$buildTools = Get-ChildItem (Join-Path $Sdk 'build-tools') -Directory |
              Sort-Object Name -Descending | Select-Object -First 1
if (-not $buildTools) { throw "no build-tools in $Sdk" }
$zipalign   = Join-Path $buildTools.FullName 'zipalign.exe'
$apksigner  = Join-Path $buildTools.FullName 'apksigner.bat'

$key  = Join-Path $KeysDir 'platform.pk8'
$cert = Join-Path $KeysDir 'platform.x509.pem'
if (-not (Test-Path $key) -or -not (Test-Path $cert)) {
    throw "platform key not found in $KeysDir"
}

if (-not $env:JAVA_HOME) {
    $settings = (& java -XshowSettings:properties -version 2>&1 | Out-String)
    $m = [regex]::Match($settings, 'java\.home = (.+)')
    if ($m.Success) { $env:JAVA_HOME = $m.Groups[1].Value.Trim() }
}
$env:ANDROID_HOME = $Sdk
$env:ANDROID_SDK_ROOT = $Sdk

if (-not (Test-Path (Join-Path $here 'local.properties'))) {
    "sdk.dir=$($Sdk.Replace('\', '\\'))" |
        Set-Content (Join-Path $here 'local.properties') -Encoding ascii
}

Push-Location $here
try {
    $tasks = $Modules | ForEach-Object { ":$($_):assembleRelease" }
    Write-Host ("gradle " + ($tasks -join ' '))
    & (Join-Path $here 'gradlew.bat') --no-daemon --console=plain @tasks
    if ($LASTEXITCODE) { throw 'gradle build failed' }
}
finally {
    Pop-Location
}

if (-not (Test-Path $Out)) { New-Item -ItemType Directory $Out | Out-Null }

foreach ($m in $Modules) {
    $dir = Join-Path $here "$m\build\outputs\apk\release"
    $unsigned = Get-ChildItem $dir -Filter '*-unsigned.apk' -ErrorAction SilentlyContinue |
                Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if (-not $unsigned) { throw "release APK not found for :$m under $dir" }

    $name = $Names[$m]
    $aligned = Join-Path $Out ("{0}-aligned.apk" -f $m)
    $signed  = Join-Path $Out $name

    Write-Host "zipalign $name..."
    & $zipalign -p -f 4 $unsigned.FullName $aligned
    if ($LASTEXITCODE) { throw "zipalign failed for $m" }

    Write-Host "apksigner $name..."
    & $apksigner sign --key $key --cert $cert `
        --v1-signing-enabled true --v2-signing-enabled true `
        --out $signed $aligned
    if ($LASTEXITCODE) { throw "apksigner failed for $m" }
    Remove-Item $aligned -ErrorAction SilentlyContinue

    Write-Host ("OK: {0} ({1:N0} bytes)" -f $name, (Get-Item $signed).Length)
}
exit 0
