@echo off
setlocal enabledelayedexpansion
set SERIAL=%~1
if "%SERIAL%"=="" set SERIAL=SK38IL93AL4KR7NC

echo ============================================
echo  ZerOS I 1.0 for TK-P86 (fastboot install)
echo ============================================
echo.
echo  This erases user data on the tablet.
echo  Make sure adb and fastboot are in PATH.
echo.
pause

adb -s %SERIAL% reboot bootloader
timeout /t 12 /nobreak >nul

fastboot -s %SERIAL% -S 16M flash system system.img
if errorlevel 1 goto fail
fastboot -s %SERIAL% flash boot boot.img
if errorlevel 1 goto fail

rem "fastboot -w" formats userdata at the size the bootloader reports (800 MB),
rem which leaves /data at 771 MB. Erasing it instead lets Android create the
rem filesystem on the real 24 GB partition.
echo Wiping data...
fastboot -s %SERIAL% erase userdata
fastboot -s %SERIAL% erase metadata
fastboot -s %SERIAL% reboot

echo.
echo Waiting for Android (up to 6 minutes)...
set /a tries=0
:wait
timeout /t 5 /nobreak >nul
set /a tries+=1
for /f %%b in ('adb -s %SERIAL% shell getprop sys.boot_completed 2^>nul') do (
    if "%%b"=="1" goto magisk
)
if %tries% geq 72 goto noboot
goto wait

:magisk
echo.
echo Installing Magisk manager...
adb -s %SERIAL% install -r Magisk.apk
echo.
echo Done. ZerOS I 1.0 is installed.
echo Open Magisk once and let it finish setup to get root.
goto end

:noboot
echo.
echo WARNING: Android did not report a finished boot.
echo If it boots later, install the manager manually:
echo   adb install -r Magisk.apk
goto end

:fail
echo.
echo ERROR: fastboot failed. Check the cable/port and that the bootloader is unlocked.

:end
echo.
pause
