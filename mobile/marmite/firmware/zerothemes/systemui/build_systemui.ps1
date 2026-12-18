# Rebuild SystemUI.apk with the ZerOS Polish QS-tile patch (marmite).
#
# Only classes.dex is touched: the APK is decoded with -r (raw resources), the
# smali is patched, assembled back and swapped into a copy of the original APK,
# so resources.arsc and res/ stay byte-identical. The result is re-signed with
# the AOSP platform test key (SystemUI is a platform app).
#
# Needs: JDK 21, apktool, zipalign, apksigner, python, adb.
#
#   powershell -File build_systemui.ps1                 # собрать в dist\SystemUI.apk
#   powershell -File build_systemui.ps1 -Install        # ещё и поставить на телефон
#
# Всё делается в ASCII-временном каталоге: java-инструменты не открывают
# кириллические пути.

param(
    [string]$Apk    = '',                          # исходный SystemUI.apk; по умолчанию тянется с телефона
    [string]$Keys   = 'C:\work\settings_apk\keys', # платформенный ключ (platform.pk8 / platform.x509.pem)
    [string]$Serial = 'a886e8b4',
    [string]$Out    = '',                          # по умолчанию dist\SystemUI.apk рядом со скриптом
    [switch]$Install
)

$ErrorActionPreference = 'Stop'

$here      = Split-Path -Parent $MyInvocation.MyCommand.Path
$Tools     = 'C:\Program Files (x86)\APK Editor Studio\tools'
$Apktool   = Join-Path $Tools 'apktool.jar'
$Apksigner = Join-Path $Tools 'apksigner.jar'
$Zipalign  = Join-Path $Tools 'zipalign.exe'
$Jdk       = 'C:\Program Files\Java\jdk-21.0.12.1'
if (-not (Test-Path (Join-Path $Jdk 'bin\java.exe')) -and $env:JAVA_HOME) { $Jdk = $env:JAVA_HOME }
$Java = Join-Path $Jdk 'bin\java.exe'

foreach ($t in @($Java, $Apktool, $Apksigner, $Zipalign)) {
    if (-not (Test-Path $t)) { throw "missing: $t" }
}
if (-not $Out) { $Out = Join-Path $here 'dist\SystemUI.apk' }

$work = Join-Path ([IO.Path]::GetTempPath()) ('systemui-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $work | Out-Null

try {
    if (-not $Apk) {
        $Apk = Join-Path $work 'SystemUI-stock.apk'
        & adb -s $Serial pull /system/product/priv-app/SystemUI/SystemUI.apk $Apk
        if ($LASTEXITCODE -ne 0) { throw 'adb pull failed' }
    } elseif ($Apk -ne (Join-Path $work (Split-Path $Apk -Leaf))) {
        # кириллический путь к исходнику -> копия в ASCII-каталог
        $copy = Join-Path $work (Split-Path $Apk -Leaf)
        Copy-Item -LiteralPath $Apk $copy -Force
        $Apk = $copy
    }

    $Patch = Join-Path $work 'patch_systemui.py'
    $Swap  = Join-Path $work 'swap_dex.py'
    Copy-Item (Join-Path $here 'patch_systemui.py') $Patch -Force
    Copy-Item (Join-Path $here 'swap_dex.py') $Swap -Force

    $dec = Join-Path $work 'dec'
    & $Java -Xmx6g -jar $Apktool d -r -f -o $dec $Apk | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'apktool d failed' }

    & python $Patch (Join-Path $dec 'smali')
    if ($LASTEXITCODE -ne 0) { throw 'patch_systemui.py failed' }

    # apktool собирает патченный smali; из результата берём только classes.dex.
    $rebuilt = Join-Path $work 'rebuilt.apk'
    & $Java -Xmx6g -jar $Apktool b $dec -o $rebuilt | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'apktool b failed' }

    $unsigned = Join-Path $work 'out-unsigned.apk'
    & python $Swap $Apk $rebuilt $unsigned
    if ($LASTEXITCODE -ne 0) { throw 'swap_dex.py failed' }

    $aligned = Join-Path $work 'out-aligned.apk'
    & $Zipalign -p -f 4 $unsigned $aligned
    if ($LASTEXITCODE -ne 0) { throw 'zipalign failed' }

    $pk8 = Join-Path $Keys 'platform.pk8'
    $pem = Join-Path $Keys 'platform.x509.pem'
    foreach ($f in @($pk8, $pem)) {
        if (-not (Test-Path $f)) { throw "missing key: $f" }
    }

    $signed = Join-Path $work 'SystemUI-signed.apk'
    & $Java -jar $Apksigner sign --key $pk8 --cert $pem `
        --min-sdk-version 29 --v1-signing-enabled true --v2-signing-enabled true `
        --out $signed $aligned
    if ($LASTEXITCODE -ne 0) { throw 'apksigner sign failed' }
    & $Java -jar $Apksigner verify --print-certs $signed | Select-String 'SHA-256'
    if ($LASTEXITCODE -ne 0) { throw 'apksigner verify failed' }

    New-Item -ItemType Directory -Force (Split-Path -Parent $Out) | Out-Null
    Copy-Item -LiteralPath $signed -Destination $Out -Force
    Write-Host ("OK: {0}  ({1:N0} bytes)" -f $Out, (Get-Item -LiteralPath $Out).Length)

    if ($Install) {
        & adb -s $Serial push $Out /data/local/tmp/SystemUI.apk
        if ($LASTEXITCODE -ne 0) { throw 'adb push failed' }
        # Стоковый APK остаётся в /data/zerobak: откат — cp + killall.
        & adb -s $Serial shell "mkdir -p /data/zerobak; " +
            "[ -f /data/zerobak/SystemUI-stock.apk ] || cp -f /system/product/priv-app/SystemUI/SystemUI.apk /data/zerobak/SystemUI-stock.apk; " +
            "mount -o rw,remount /; " +
            "cp -f /data/local/tmp/SystemUI.apk /system/product/priv-app/SystemUI/SystemUI.apk && " +
            "chmod 644 /system/product/priv-app/SystemUI/SystemUI.apk && sync && echo pushed"
        if ($LASTEXITCODE -ne 0) { throw 'adb install failed' }
        & adb -s $Serial shell "killall com.android.systemui"
        Write-Host 'SystemUI restarted'
    }
}
finally {
    Remove-Item -LiteralPath $work -Recurse -Force -ErrorAction SilentlyContinue
}
