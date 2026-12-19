# Build the ZerOS About-screen overlay for the LineageOS 17.1 GSI on TK-P86.
#
# The overlay only replaces Settings' res/xml/firmware_version.xml. The payload
# is not built from XML sources: it is the layout compiled into the device's own
# Settings.apk with a few titles rewritten (see patch_titles.py), so every key,
# controller and string id is exactly the one this build uses. The overlay
# itself is built against the device's framework/Settings and then gets the
# payload swapped in, the same way the phone overlay works.
#
#   powershell -File build_tkp86_about.ps1 -Settings <Settings.apk> -Framework <framework-res.apk>

param(
    [string]$Settings = 'G:\work\tkp86-diag\Settings.apk',
    [string]$Framework = 'G:\work\tkp86-diag\framework-res.apk',
    [string]$KeysDir = 'C:\work\settings_apk\keys',
    [string]$Out = 'G:\sillytech\opencodes\ZerOS\mobile\tk-p86\firmware\zerobrand\ZerOSAbout.apk',
    [string]$WorkDir = (Join-Path $env:TEMP 'zerobrand_about_tkp86')
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$aapt2 = 'G:\Android-sdk\build-tools\37.0.0\aapt2.exe'
$zipalign = 'G:\Android-sdk\build-tools\37.0.0\zipalign.exe'
$apksigner = 'G:\Android-sdk\build-tools\37.0.0\apksigner.bat'

foreach ($f in @($aapt2, $zipalign, $apksigner, $Settings, $Framework,
                 (Join-Path $KeysDir 'platform.pk8'),
                 (Join-Path $KeysDir 'platform.x509.pem'))) {
    if (-not (Test-Path $f)) { throw "missing: $f" }
}

$payload = Join-Path $WorkDir 'firmware_version_tkp86.bin'

Push-Location $WorkDir
try {
    # 1. layout compiled into the target Settings.apk, titles rewritten
    python (Join-Path $WorkDir 'extract_xml.py') $Settings (Join-Path $WorkDir 'firmware_version.bin')
    if ($LASTEXITCODE -ne 0) { throw 'extract_xml failed' }
    python (Join-Path $here 'patch_titles.py') (Join-Path $WorkDir 'firmware_version.bin') $payload
    if ($LASTEXITCODE -ne 0) { throw 'patch_titles failed' }

    # 2. skeleton overlay so the resource table declares xml/firmware_version
    & $aapt2 compile --dir res -o compiled.zip
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 compile failed' }
    & $aapt2 link -o unsigned.apk --manifest AndroidManifest.xml `
        -I $Framework -I $Settings --auto-add-overlay compiled.zip
    if ($LASTEXITCODE -ne 0) { throw 'aapt2 link failed' }

    # 3. swap the skeleton layout for the patched one
    python (Join-Path $WorkDir 'replace_xml.py') unsigned.apk $payload filled.apk
    if ($LASTEXITCODE -ne 0) { throw 'replace_xml failed' }

    & $zipalign -f -p 4 filled.apk aligned.apk
    if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

    & $apksigner sign --key (Join-Path $KeysDir 'platform.pk8') `
        --cert (Join-Path $KeysDir 'platform.x509.pem') `
        --min-sdk-version 29 --v1-signing-enabled true --v2-signing-enabled true `
        --out signed.apk aligned.apk
    if ($LASTEXITCODE -ne 0) { throw 'apksigner failed' }
} finally { Pop-Location }

New-Item -ItemType Directory -Force (Split-Path -Parent $Out) | Out-Null
Copy-Item (Join-Path $WorkDir 'signed.apk') $Out -Force
Get-Item $Out | Select-Object FullName, Length
& $aapt2 dump resources $Out | Select-String -Pattern 'resource 0x' | ForEach-Object { $_.Line.Trim() }
