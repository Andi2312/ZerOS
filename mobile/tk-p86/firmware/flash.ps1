param([string]$Serial = 'SK38IL93AL4KR7NC')
$ErrorActionPreference = 'Continue'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host '============================================'
Write-Host ' ZerOS I 1.0 for TK-P86 (fastboot install)'
Write-Host '============================================'
Write-Host ''
Write-Host 'This erases user data on the tablet.'
if ((Read-Host 'Continue? [y/N]') -notmatch '^[Yy]') { return }

adb -s $Serial reboot bootloader
Start-Sleep -Seconds 12

fastboot -s $Serial -S 16M flash system (Join-Path $here 'system.img')
if ($LASTEXITCODE -ne 0) { throw 'fastboot flash system failed' }
fastboot -s $Serial flash boot (Join-Path $here 'boot.img')
if ($LASTEXITCODE -ne 0) { throw 'fastboot flash boot failed' }

# "fastboot -w" formats userdata at the size the bootloader reports (800 MB),
# which leaves /data at 771 MB. Erasing it instead lets Android create the
# filesystem on the real 24 GB partition.
Write-Host 'Wiping data...'
fastboot -s $Serial erase userdata
fastboot -s $Serial erase metadata
fastboot -s $Serial reboot

Write-Host 'Waiting for Android (up to 6 minutes)...'
for ($i = 0; $i -lt 72; $i++) {
    Start-Sleep -Seconds 5
    $b = (adb -s $Serial shell getprop sys.boot_completed 2>$null)
    if ($b -and $b.Trim() -eq '1') {
        Write-Host 'Installing Magisk manager...'
        adb -s $Serial install -r (Join-Path $here 'Magisk.apk')
        Write-Host 'Done. ZerOS I 1.0 is installed.'
        Write-Host 'Open Magisk once and let it finish setup to get root.'
        return
    }
}

Write-Host 'WARNING: Android did not report a finished boot.'
Write-Host 'If it boots later, install the manager manually:'
Write-Host '  adb install -r Magisk.apk'
