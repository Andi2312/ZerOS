# -*- coding: utf-8 -*-
"""Build the full ZerOS I TWRP zip for a5xelte (same idea as marmite's full/).

The zip installs the OS by writing a raw system image to the partition:
system.img is deflated inside the zip and TWRP's unzip streams it straight to
the block device.

    python make_full_zip.py [system.img]

Without arguments it takes full/system.img. The image is the system partition
itself (3 145 728 000 bytes on a5xelte), so it is not stored in git:

    adb reboot recovery
    adb shell 'dd if=/dev/block/platform/13540000.dwmmc0/by-name/SYSTEM \
                    of=/sdcard/system.img bs=4M'
    adb pull /sdcard/system.img full/system.img

a5xelte has no separate vendor partition (/vendor -> /system/vendor), so this
image is the whole ZerOS; the boot partition stays LineageOS 17.1.
"""
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = HERE
DIST = os.path.join(ROOT, 'dist')
VERSION = '1.0-beta2'
OUT = os.path.join(DIST, 'ZerOS-I-%s-a5xelte-full.zip' % VERSION)
SEVEN_ZIP = r'C:\Program Files (x86)\AOMEI Partition Assistant\7z.exe'

IMAGE = 'system.img'


def add(z, name, src, mode):
    info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
    info.external_attr = (0o100000 | mode) << 16
    info.compress_type = zipfile.ZIP_DEFLATED
    with open(src, 'rb') as f:
        z.writestr(info, f.read())


def pack(stage, out):
    if os.path.exists(SEVEN_ZIP):
        names = ['META-INF', 'README.txt', IMAGE]
        cmd = [SEVEN_ZIP, 'a', '-tzip', '-mx=5', '-y', out] + names
        subprocess.run(cmd, cwd=stage, check=True,
                       stdout=subprocess.DEVNULL)
        return '7z'
    with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for name in ('META-INF/com/google/android/updater-script',
                     'META-INF/com/google/android/update-binary'):
            add(z, name, os.path.join(stage, name),
                0o755 if name.endswith('update-binary') else 0o644)
        add(z, 'README.txt', os.path.join(stage, 'README.txt'), 0o644)
        add(z, IMAGE, os.path.join(stage, IMAGE), 0o644)
    return 'zipfile'


def main():
    image = os.path.abspath(sys.argv[1] if len(sys.argv) > 1
                            else os.path.join(HERE, 'full', IMAGE))
    if not os.path.exists(image):
        raise SystemExit('нет образа: %s' % image)

    stage = tempfile.mkdtemp(prefix='zerofull-')
    try:
        shutil.copy2(os.path.join(HERE, 'full', 'README.txt'), stage)
        shutil.copytree(os.path.join(HERE, 'full', 'META-INF'),
                        os.path.join(stage, 'META-INF'))

        # Hard link instead of a 3 GB copy when both paths are on one volume.
        link = os.path.join(stage, IMAGE)
        try:
            os.link(image, link)
        except OSError:
            shutil.copy2(image, link)

        size = os.path.getsize(image)

        os.makedirs(DIST, exist_ok=True)
        if os.path.exists(OUT):
            os.remove(OUT)
        how = pack(stage, OUT)
    finally:
        shutil.rmtree(stage, ignore_errors=True)

    print('OK: %s  (%d bytes, image %d bytes, %s)'
          % (OUT, os.path.getsize(OUT), size, how))


if __name__ == '__main__':
    main()
