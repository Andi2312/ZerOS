# -*- coding: utf-8 -*-
"""Build the full ZerOS I TWRP zip for a5xelte (same idea as marmite's full/).

The zip installs the OS by writing raw images to their partitions: boot.img
and system.img are deflated inside the zip and TWRP's unzip streams them
straight to the block devices.

    python make_full_zip.py [system.img] [boot.img]

Without arguments it takes full/system.img and full/boot.img. Neither image is
stored in git (see .gitignore):

  system.img - the ZerOS system partition, shrunk to its minimum ext4 size
               (1 132 220 416 bytes instead of the 3 145 728 000-byte
               partition, so the install writes 1 GB, not 3 GB):

    adb reboot recovery
    adb shell 'dd if=/dev/block/platform/13540000.dwmmc0/by-name/SYSTEM \
                    of=/sdcard/system.img bs=4M'
    adb pull /sdcard/system.img full/system.img

    then shrink it in TWRP:
    losetup /dev/block/loop0 /sdcard/system.img
    e2fsck -f -y /dev/block/loop0
    resize2fs -M /dev/block/loop0
    # blocks from tune2fs -l, then cut the file to blocks * 4096 bytes

  boot.img   - stock LineageOS 17.1 boot, taken from Magisk's backup of the
               original partition (/data/magisk_backup_*/boot.img.gz).

a5xelte has no separate vendor partition (/vendor -> /system/vendor), so
system.img is all of ZerOS.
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

IMAGES = ('boot.img', 'system.img')


def add(z, name, src, mode):
    info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
    info.external_attr = (0o100000 | mode) << 16
    info.compress_type = zipfile.ZIP_DEFLATED
    with open(src, 'rb') as f:
        z.writestr(info, f.read())


def pack(stage, out):
    if os.path.exists(SEVEN_ZIP):
        names = ['META-INF', 'README.txt'] + list(IMAGES)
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
        for name in IMAGES:
            add(z, name, os.path.join(stage, name), 0o644)
    return 'zipfile'


def main():
    overrides = dict(zip(('system.img', 'boot.img'), sys.argv[1:]))
    sources = [os.path.abspath(overrides.get(name)
                               or os.path.join(HERE, 'full', name))
               for name in IMAGES]
    sizes = []
    for src in sources:
        if not os.path.exists(src):
            raise SystemExit('нет образа: %s' % src)
        sizes.append(os.path.getsize(src))

    stage = tempfile.mkdtemp(prefix='zerofull-')
    try:
        shutil.copy2(os.path.join(HERE, 'full', 'README.txt'), stage)
        shutil.copytree(os.path.join(HERE, 'full', 'META-INF'),
                        os.path.join(stage, 'META-INF'))

        for src, name in zip(sources, IMAGES):
            link = os.path.join(stage, name)
            try:
                os.link(src, link)      # no multi-GB copy on one volume
            except OSError:
                shutil.copy2(src, link)

        os.makedirs(DIST, exist_ok=True)
        if os.path.exists(OUT):
            os.remove(OUT)
        how = pack(stage, OUT)
    finally:
        shutil.rmtree(stage, ignore_errors=True)

    print('OK: %s  (%d bytes; %s; %s)'
          % (OUT, os.path.getsize(OUT),
             ', '.join('%s %d' % (n, s) for n, s in zip(IMAGES, sizes)),
             how))


if __name__ == '__main__':
    main()
