# Сборка польской темы ZerOS: два RRO-оверлея и приложение-переключатель.
#
#   dist\ZerOSPolish.apk     - оверлей фреймворка (акцент, фоны)
#   dist\ZerOSPolishSys.apk  - оверлей SystemUI (шторка, уведомления, меню питания)
#   dist\ZerOSThemes.apk     - приложение org.zeroc.themes (выбор темы)
#
# Инструменты: aapt2 -> javac -> d8 -> zipalign -> apksigner с платформенным
# ключом (оверлеи и приложение — платформенные, иначе оверлеи не применятся).
# Сборка идёт в ASCII-временном каталоге: aapt2/apksigner не открывают
# кириллические пути.
#
#   powershell -File build_zerothemes.ps1
#   powershell -File build_zerothemes.ps1 -Install      # + поставить на телефон

param(
    [string]$PlatformDir = 'G:\Android-sdk\platforms\android-36',
    [string]$BuildTools  = 'G:\Android-sdk\build-tools\37.0.0',
    [string]$KeysDir     = 'C:\work\settings_apk\keys',
    [string]$Serial      = 'a886e8b4',
    [switch]$Install
)

$ErrorActionPreference = 'Continue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$dist = Join-Path $here 'dist'

$aapt2      = Join-Path $BuildTools 'aapt2.exe'
$d8         = Join-Path $BuildTools 'd8.bat'
$zipalign   = Join-Path $BuildTools 'zipalign.exe'
$apksigner  = Join-Path $BuildTools 'apksigner.bat'
$androidJar = Join-Path $PlatformDir 'android.jar'
$pk8        = Join-Path $KeysDir 'platform.pk8'
$pem        = Join-Path $KeysDir 'platform.x509.pem'

foreach ($p in ($aapt2, $d8, $zipalign, $apksigner, $androidJar, $pk8, $pem)) {
    if (-not (Test-Path -LiteralPath $p)) { throw "missing $p" }
}

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

$work = Join-Path ([IO.Path]::GetTempPath()) ('zerothemes-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory $work | Out-Null

function Build-Apk([string]$proj, [string]$outApk, [bool]$hasCode, [string]$libApk = '') {
    $name = [IO.Path]::GetFileNameWithoutExtension($outApk)
    # aapt2 не открывает кириллические пути — собираем копию в ASCII-каталоге.
    $projLocal = Join-Path $work "proj-$name"
    Copy-Item -LiteralPath $proj $projLocal -Recurse -Force
    $proj = $projLocal

    $resZip  = Join-Path $work "$name-res.zip"
    $base    = Join-Path $work "$name-base.apk"
    $gen     = Join-Path $work "$name-gen"
    $classes = Join-Path $work "$name-classes"
    New-Item -ItemType Directory -Force $gen, $classes | Out-Null

    & $aapt2 compile --dir (Join-Path $proj 'res') -o $resZip 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed: $proj" }

    # $libApk — цель оверлея, если оверлей ссылается на её ресурсы (например,
    # стиль «Настроек» с родителем из Settings.apk).
    $linkArgs = @('link', '-o', $base, '-I', $androidJar)
    if ($libApk) { $linkArgs += @('-I', $libApk) }
    $linkArgs += @('--manifest', (Join-Path $proj 'AndroidManifest.xml'),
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

    $aligned = Join-Path $work "$name-aligned.apk"
    & $zipalign -f -p 4 $base $aligned 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "zipalign failed: $proj" }

    New-Item -ItemType Directory -Force (Split-Path -Parent $outApk) | Out-Null
    & $apksigner sign --key $pk8 --cert $pem --min-sdk-version 29 `
        --v1-signing-enabled true --v2-signing-enabled true --v4-signing-enabled false `
        --out $outApk $aligned 2>&1 | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "apksigner failed: $proj" }

    Write-Host ("built {0} ({1:N0} bytes)" -f (Split-Path $outApk -Leaf), (Get-Item -LiteralPath $outApk).Length)
}

try {
    $polish    = Join-Path $dist 'ZerOSPolish.apk'
    $polishSys = Join-Path $dist 'ZerOSPolishSys.apk'
    $polishSet = Join-Path $dist 'ZerOSPolishSettings.apk'
    $themes    = Join-Path $dist 'ZerOSThemes.apk'

    # Оверлей «Настроек» ссылается на их стиль Theme.Settings.HomeBase,
    # поэтому линкуется вместе с Settings.apk (тянем с телефона).
    $settingsApk = Join-Path $work 'Settings.apk'
    & adb -s $Serial pull /system/product/priv-app/Settings/Settings.apk $settingsApk 2>&1 | Out-Null
    if (-not (Test-Path $settingsApk)) { throw 'Settings.apk not pulled' }

    Build-Apk (Join-Path $here 'ovl\polish-android')  $polish    $false
    Build-Apk (Join-Path $here 'ovl\polish-systemui') $polishSys $false
    Build-Apk (Join-Path $here 'ovl\polish-settings') $polishSet $false $settingsApk
    Build-Apk (Join-Path $here 'app')                 $themes    $true

    if ($Install) {
        foreach ($apk in @($polish, $polishSys, $polishSet, $themes)) {
            & adb -s $Serial install -r -d $apk | Select-Object -Last 1
        }
    }
}
finally {
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
}
