# -*- coding: utf-8 -*-
"""Build the ZerOS I TWRP-less fastboot package for TK-P86.

There is no TWRP for this tablet and its LK refuses `fastboot boot`, so a
recovery zip cannot be used. The package is a plain zip with the two images
and a script that flashes them with fastboot:

    system.img  - ZerOS system partition (LineageOS 17.1 GSI + branding),
                  shrunk with `resize2fs -M` before packing
    boot.img    - Magisk 31.1 patched boot (root for ZerOS Lab)

    python make_full_zip.py [system.img] [boot.img]

Without arguments it takes full/system.img and full/boot.img. Images are not
stored in git (*.img in .gitignore).

After flashing, `fastboot -w` leaves /data at ~800 MiB because the LK does not
report the partition size; the package script grows it back with resize2fs.
"""
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
DIST = os.path.join(HERE, 'dist')
VERSION = '1.0'
OUT = os.path.join(DIST, 'ZerOS-I-%s-tk-p86-full.zip' % VERSION)
SEVEN_ZIP = r'C:\Program Files\7-Zip\7z.exe'

IMAGES = ('system.img', 'boot.img')
EXTRAS = ('flash.bat', 'flash.ps1', 'README.txt', 'md5sums.txt', 'Magisk.apk')
# Must match the version the boot image is patched with (31.1): the daemon
# rejects a manager from a different build ("APK version too low").
MAGISK = r'G:\кирпич\zeroc\tk-p86\magisk\Magisk-v31.1.apk'


def md5(path):
    h = hashlib.md5()
    with open(path, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def add(z, name, src, mode):
    info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
    info.external_attr = (0o100000 | mode) << 16
    info.compress_type = zipfile.ZIP_DEFLATED
    with open(src, 'rb') as f:
        z.writestr(info, f.read())


def main():
    system = sys.argv[1] if len(sys.argv) > 1 else os.path.join(HERE, 'full', 'system.img')
    boot = sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, 'full', 'boot.img')

    for path in (system, boot):
        if not os.path.isfile(path):
            print('FATAL: no image:', path)
            return 1
        print('%-12s %d bytes' % (os.path.basename(path), os.path.getsize(path)))

    os.makedirs(DIST, exist_ok=True)

    stage = tempfile.mkdtemp(prefix='zerotkp86-')
    try:
        shutil.copy2(system, os.path.join(stage, 'system.img'))
        shutil.copy2(boot, os.path.join(stage, 'boot.img'))
        for name in ('flash.bat', 'flash.ps1', 'README.txt'):
            shutil.copy2(os.path.join(HERE, name), os.path.join(stage, name))
        if not os.path.isfile(MAGISK):
            print('FATAL: no Magisk.apk:', MAGISK)
            return 1
        shutil.copy2(MAGISK, os.path.join(stage, 'Magisk.apk'))

        sums = []
        for name in ('system.img', 'boot.img'):
            sums.append('%s  %s' % (md5(os.path.join(stage, name)), name))
        with open(os.path.join(stage, 'md5sums.txt'), 'w', encoding='utf-8',
                  newline='\n') as f:
            f.write('\n'.join(sums) + '\n')

        if os.path.exists(OUT):
            os.remove(OUT)
        if os.path.isfile(SEVEN_ZIP):
            cmd = [SEVEN_ZIP, 'a', '-tzip', '-mx=5', '-y', OUT] + list(EXTRAS) + list(IMAGES)
            subprocess.run(cmd, cwd=stage, check=True, stdout=subprocess.DEVNULL)
            how = '7z'
        else:
            with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
                for name in EXTRAS:
                    add(z, name, os.path.join(stage, name), 0o644)
                for name in IMAGES:
                    add(z, name, os.path.join(stage, name), 0o644)
            how = 'zipfile'
        print('OK: %s  (%d bytes, %s)' % (OUT, os.path.getsize(OUT), how))
    finally:
        shutil.rmtree(stage, ignore_errors=True)
    return 0


if __name__ == '__main__':
    sys.exit(main())
