# -*- coding: utf-8 -*-
"""Build the full ZerOS I TWRP zip for a5xelte (same idea as marmite's full/).

The zip installs the OS by writing raw images to their partitions: boot.img
and system.img are deflated inside the zip and TWRP's unzip streams them
straight to the block devices. profiles.xml seeds the LineageOS system
profiles on a wiped data partition.

    python make_full_zip.py [system.img] [boot.img]

Without arguments it takes full/system.img and full/boot.img. Neither image is
stored in git (see .gitignore):

  system.img - the ZerOS system partition, shrunk to its minimum ext4 size
               (1 119 879 168 bytes instead of the 3 145 728 000-byte
               partition, so the install writes 1.1 GB, not 3 GB). The
               installer grows the filesystem back to the whole partition
               after writing it:

    adb reboot recovery
    adb shell 'umount /system; e2fsck -f -y /dev/block/mmcblk0p20;
               resize2fs -M /dev/block/mmcblk0p20'
    # Block count from tune2fs -l, then:
    adb shell 'dd if=/dev/block/mmcblk0p20 of=/sdcard/system.img \
                    bs=4096 count=<blocks>'
    adb pull /sdcard/system.img full/system.img
    adb shell 'resize2fs /dev/block/mmcblk0p20'

  boot.img   - stock LineageOS 17.1 boot, taken from Magisk's backup of the
               original partition (/data/magisk_backup_*/boot.img.gz).

a5xelte has no separate vendor partition (/vendor -> /system/vendor), so
system.img is all of ZerOS.
"""
import hashlib
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = HERE
DIST = os.path.join(ROOT, 'dist')
ZERO = os.path.join(os.path.dirname(ROOT), 'zerohome')
VERSION = '1.0-beta3'
OUT = os.path.join(DIST, 'ZerOS-I-%s-a5xelte-full.zip' % VERSION)
SEVEN_ZIP = r'C:\Program Files (x86)\AOMEI Partition Assistant\7z.exe'

IMAGES = ('boot.img', 'system.img')
EXTRA = ('profiles.xml', 'md5sums.txt')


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


def pack(stage, out):
    if os.path.exists(SEVEN_ZIP):
        names = ['META-INF', 'README.txt'] + list(EXTRA) + list(IMAGES)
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
        for name in EXTRA:
            add(z, name, os.path.join(stage, name), 0o644)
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
            raise SystemExit('missing image: %s' % src)
        sizes.append(os.path.getsize(src))

    stage = tempfile.mkdtemp(prefix='zerofull-')
    try:
        shutil.copy2(os.path.join(HERE, 'full', 'README.txt'), stage)
        shutil.copytree(os.path.join(HERE, 'full', 'META-INF'),
                        os.path.join(stage, 'META-INF'))
        shutil.copy2(os.path.join(ZERO, 'profiles.xml'), stage)

        for src, name in zip(sources, IMAGES):
            link = os.path.join(stage, name)
            try:
                os.link(src, link)      # no multi-GB copy on one volume
            except OSError:
                shutil.copy2(src, link)

        with open(os.path.join(stage, 'md5sums.txt'), 'w',
                  encoding='utf-8', newline='\n') as f:
            for src, name in zip(sources, IMAGES):
                f.write('%s  %s\n' % (md5(src), name))
            f.write('%s  profiles.xml\n'
                    % md5(os.path.join(ZERO, 'profiles.xml')))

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
