# -*- coding: utf-8 -*-
"""Build the ZerOS I TWRP patch zip for a5xelte (same idea as marmite's).

The zip writes ZerOS files straight into /system: properties, boot animation
and the static overlays. The installer is patch/META-INF/.../update-binary,
the unpacked payload is checked against md5sums.txt before anything is
written; there is no check afterwards.

    python make_patch_zip.py

Needs the stock build.prop of the base system: direct/build.prop.stock is the
one dumped from lineage-17.1-20220213-NIGHTLY-a5xelte. The props are patched
at build time by direct/patch_build_prop.py, so there is one source for them.
"""
import hashlib
import os
import shutil
import sys
import tempfile
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = HERE
DIST = os.path.join(ROOT, 'dist')
STOCK = os.path.join(ROOT, 'direct', 'build.prop.stock')
ZERO = os.path.join(os.path.dirname(ROOT), 'zerohome')
VERSION = '1.0-beta3'
OUT = os.path.join(DIST, 'ZerOS-I-%s-a5xelte-patch.zip' % VERSION)

sys.path.insert(0, ROOT)
sys.path.insert(0, os.path.join(ROOT, 'direct'))
from make_zip import (BOOT, LABEL, LOGO, PERMS, THEME, UPDATER, WALLPAPER,
                      bootanimation)
from patch_build_prop import patch  # noqa: E402

PAYLOAD = [
    'system/build.prop',
    'system/media/bootanimation.zip',
    'system/product/overlay/ZerOSAbout.apk',
    'system/product/overlay/ZerOSAccent.apk',
    'system/product/overlay/ZerOSFont.apk',
    'system/product/overlay/ZerOSShape.apk',
    'system/product/overlay/ZerOSLogo.apk',
    'system/product/overlay/ZerOSUpdater.apk',
    'system/product/overlay/ZerOSRecents.apk',
    'system/product/overlay/ZerOSQs.apk',
    'system/product/priv-app/MitaWallpaper/MitaWallpaper.apk',
    'system/product/etc/permissions/privapp-permissions-mitawallpaper.xml',
    'system/priv-app/Lawnchair/Lawnchair.apk',
    'system/priv-app/ZerOSSetup/ZerOSSetup.apk',
    'system/etc/permissions/privapp-permissions-lawnchair.xml',
    'system/etc/permissions/privapp-permissions-zerosetup.xml',
    'system/etc/sysconfig/lawnchair-hiddenapi-package-whitelist.xml',
    'system/etc/default-permissions/default-permissions-lawnchair.xml',
    'profiles.xml',
]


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
    missing = [p for p in [BOOT, LOGO, LABEL, UPDATER, STOCK, WALLPAPER, PERMS]
               + THEME if not os.path.exists(p)]
    if missing:
        raise SystemExit('нет ассетов:\n  ' + '\n  '.join(missing))

    stage = tempfile.mkdtemp(prefix='zeropatch-')
    try:
        system = os.path.join(stage, 'system')
        overlay = os.path.join(system, 'product', 'overlay')
        media = os.path.join(system, 'media')
        privapp = os.path.join(system, 'product', 'priv-app', 'MitaWallpaper')
        perms = os.path.join(system, 'product', 'etc', 'permissions')
        lawnchair = os.path.join(system, 'priv-app', 'Lawnchair')
        zerosetup = os.path.join(system, 'priv-app', 'ZerOSSetup')
        sysperms = os.path.join(system, 'etc', 'permissions')
        sysconfig = os.path.join(system, 'etc', 'sysconfig')
        defaults = os.path.join(system, 'etc', 'default-permissions')
        for d in (overlay, media, privapp, perms, lawnchair, zerosetup,
                  sysperms, sysconfig, defaults):
            os.makedirs(d)

        for src in THEME + [LOGO, LABEL, UPDATER]:
            shutil.copy2(src, overlay)
        shutil.copy2(WALLPAPER, privapp)
        shutil.copy2(PERMS, perms)

        # ZerOS Home and the Beta 3 defaults: the same artifacts marmite uses.
        shutil.copy2(os.path.join(ZERO, 'Lawnchair.apk'), lawnchair)
        shutil.copy2(os.path.join(ZERO, 'ZerOSSetup.apk'), zerosetup)
        shutil.copy2(os.path.join(ZERO, 'ZerOSRecents.apk'), overlay)
        shutil.copy2(os.path.join(ZERO, 'ZerOSQs.apk'), overlay)
        for name in ('privapp-permissions-lawnchair.xml',
                     'privapp-permissions-zerosetup.xml'):
            shutil.copy2(os.path.join(ZERO, name), sysperms)
        shutil.copy2(os.path.join(ZERO,
                                  'lawnchair-hiddenapi-package-whitelist.xml'),
                     sysconfig)
        shutil.copy2(os.path.join(ZERO,
                                  'default-permissions-lawnchair.xml'),
                     defaults)
        shutil.copy2(os.path.join(ZERO, 'profiles.xml'), stage)
        with open(os.path.join(media, 'bootanimation.zip'), 'wb') as f:
            f.write(bootanimation(BOOT, 1080, 1920))

        with open(STOCK, encoding='utf-8') as f:
            props = patch(f.read())
        with open(os.path.join(system, 'build.prop'), 'w',
                  encoding='utf-8', newline='\n') as f:
            f.write(props)

        shutil.copytree(os.path.join(HERE, 'patch', 'META-INF'),
                        os.path.join(stage, 'META-INF'))
        shutil.copy2(os.path.join(HERE, 'patch', 'README.txt'), stage)

        sums = ''.join('%s  %s\n' % (md5(os.path.join(stage, p)), p) for p in PAYLOAD)
        with open(os.path.join(stage, 'md5sums.txt'), 'w',
                  encoding='utf-8', newline='\n') as f:
            f.write(sums)

        os.makedirs(DIST, exist_ok=True)
        if os.path.exists(OUT):
            os.remove(OUT)

        with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
            for name in ('META-INF/com/google/android/updater-script',
                         'META-INF/com/google/android/update-binary'):
                add(z, name, os.path.join(stage, name),
                    0o755 if name.endswith('update-binary') else 0o644)
            add(z, 'README.txt', os.path.join(stage, 'README.txt'), 0o644)
            add(z, 'md5sums.txt', os.path.join(stage, 'md5sums.txt'), 0o644)
            for name in PAYLOAD:
                add(z, name, os.path.join(stage, name), 0o644)
    finally:
        shutil.rmtree(stage, ignore_errors=True)

    print('OK:', OUT, os.path.getsize(OUT), 'bytes')


if __name__ == '__main__':
    main()
