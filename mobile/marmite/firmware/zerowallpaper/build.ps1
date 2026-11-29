# Build the hidden MitaWallpaper system app.
#
# The app is a live wallpaper ("Mitas" falling every two seconds). It has no
# launcher icon, and its wallpaper service is disabled in the manifest, so it
# is invisible on the phone. On the 1st of December (every year) the boot
# receiver enables the service and sets it as the wallpaper.
#
# Build in an ASCII-only directory: apksigner cannot open Cyrillic paths.
#
#   powershell -File build.ps1
#   powershell -File build.ps1 -KeysDir D:\keys -ToolsDir D:\tools

param(
    [string]$ToolsDir = 'C:\Program Files (x86)\APK Editor Studio\tools',
    [string]$KeysDir = 'C:\work\settings_apk\keys',
    [string]$BuildTools = 'G:\Android-sdk\build-tools\36.0.0',
    [string]$JdkDir = 'C:\Program Files\Java\jdk-21.0.12.1',
    [string]$AndroidJar = 'C:\work\android-all-10.jar',
    [string]$WorkDir = (Join-Path $env:TEMP 'zerowallpaper_build')
)

$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$java = Join-Path $JdkDir 'bin\java.exe'
$javac = Join-Path $JdkDir 'bin\javac.exe'
$jarTool = Join-Path $JdkDir 'bin\jar.exe'
$apktool = Join-Path $ToolsDir 'apktool.jar'
$zipalign = Join-Path $ToolsDir 'zipalign.exe'
$apksigner = Join-Path $ToolsDir 'apksigner.jar'
$d8 = Join-Path $BuildTools 'd8.bat'

foreach ($f in @($java, $javac, $apktool, $zipalign, $apksigner, $d8, $AndroidJar)) {
    if (-not (Test-Path $f)) { throw "missing: $f" }
}

Remove-Item $WorkDir -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory -Force -Path $WorkDir, "$WorkDir\classes", "$WorkDir\dex" | Out-Null
Copy-Item (Join-Path $here 'android') $WorkDir -Recurse
Copy-Item (Join-Path $here 'src') $WorkDir -Recurse
Copy-Item (Join-Path $here 'gen') $WorkDir -Recurse

# ---------- java -> dex ----------
$sources = @(Get-ChildItem (Join-Path $WorkDir 'src') -Recurse -Filter '*.java' |
    ForEach-Object { $_.FullName })
$sources += @(Get-ChildItem (Join-Path $WorkDir 'gen') -Recurse -Filter '*.java' |
    ForEach-Object { $_.FullName })
& $javac -source 8 -target 8 -nowarn -classpath $AndroidJar -d (Join-Path $WorkDir 'classes') @sources
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }

& $jarTool cf (Join-Path $WorkDir 'classes.jar') -C (Join-Path $WorkDir 'classes') .
if ($LASTEXITCODE -ne 0) { throw 'jar failed' }

& $d8 --min-api 29 --lib $AndroidJar --output (Join-Path $WorkDir 'dex') (Join-Path $WorkDir 'classes.jar')
if ($LASTEXITCODE -ne 0) { throw 'd8 failed' }

# ---------- resources + manifest ----------
& $java -jar $apktool b (Join-Path $WorkDir 'android') -o (Join-Path $WorkDir 'unsigned.apk')
if ($LASTEXITCODE -ne 0) { throw 'apktool build failed' }

# apktool copies the original classes.dex along with the decoded project;
# replace it with the one built from src/.
$swap = @'
import zipfile
src = r'UNSIGNED'
dex = r'DEX'
dst = r'SWAPPED'
zin = zipfile.ZipFile(src)
zout = zipfile.ZipFile(dst, 'w', zipfile.ZIP_DEFLATED)
for item in zin.infolist():
    if item.filename == 'classes.dex':
        continue
    zout.writestr(item, zin.read(item.filename))
zout.write(dex, 'classes.dex')
zout.close()
zin.close()
'@
$swap = $swap.Replace('UNSIGNED', (Join-Path $WorkDir 'unsigned.apk'))
$swap = $swap.Replace('DEX', (Join-Path $WorkDir 'dex\classes.dex'))
$swap = $swap.Replace('SWAPPED', (Join-Path $WorkDir 'swapped.apk'))
$py = Join-Path $WorkDir 'swap.py'
[IO.File]::WriteAllText($py, $swap, (New-Object Text.UTF8Encoding($false)))
& python $py
if ($LASTEXITCODE -ne 0) { throw 'dex swap failed' }

# ---------- align + sign with the platform key ----------
& $zipalign -f -p 4 (Join-Path $WorkDir 'swapped.apk') (Join-Path $WorkDir 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

$signed = Join-Path $WorkDir 'MitaWallpaper.apk'
& $java -jar $apksigner sign `
    --key (Join-Path $KeysDir 'platform.pk8') `
    --cert (Join-Path $KeysDir 'platform.x509.pem') `
    --min-sdk-version 29 --v1-signing-enabled true --v2-signing-enabled true `
    --out $signed (Join-Path $WorkDir 'aligned.apk')
if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }

New-Item -ItemType Directory -Force -Path (Join-Path $here 'dist') | Out-Null
Copy-Item $signed (Join-Path $here 'dist\MitaWallpaper.apk') -Force

Get-Item (Join-Path $here 'dist\MitaWallpaper.apk') | Select-Object FullName, Length, LastWriteTime
