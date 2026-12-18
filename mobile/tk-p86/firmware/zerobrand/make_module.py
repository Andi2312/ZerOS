# -*- coding: utf-8 -*-
"""Assemble the ZerOS branding Magisk module for TK-P86 (test build).

The module is a normal Magisk zip: module.prop + system.prop + a system/
tree that Magisk overlays on top of /system at boot. It is used to test the
ZerOS payload on the tablet; once it works, the same files are written into
system.img for the fastboot release.

Usage:  python make_module.py
Output: G:\\work\\tkp86-module\\zerobrand-tk-p86.zip
"""
import os
import shutil
import subprocess
import sys
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
MOBILE = os.path.dirname(os.path.dirname(os.path.dirname(HERE)))
MARMITE = os.path.join(MOBILE, 'marmite', 'firmware')
A5 = os.path.join(MOBILE, 'a5xelte', 'firmware')
ZERO = os.path.join(MARMITE, 'zerohome')

STAGE = r'G:\work\tkp86-module'
OUT = os.path.join(STAGE, 'zerobrand-tk-p86.zip')
SEVEN_ZIP = r'C:\Program Files\7-Zip\7z.exe'

# destination inside the module -> source file on disk
FILES = {
    'system/media/bootanimation.zip':
        os.path.join(HERE, 'bootanimation-800x1280.zip'),

    # static RRO overlays for LineageOS 17.1
    'system/product/overlay/ZerOSAccent.apk':
        os.path.join(MARMITE, 'zerobrand', 'theme', 'ZerOSAccent.apk'),
    'system/product/overlay/ZerOSFont.apk':
        os.path.join(MARMITE, 'zerobrand', 'theme', 'ZerOSFont.apk'),
    'system/product/overlay/ZerOSShape.apk':
        os.path.join(MARMITE, 'zerobrand', 'theme', 'ZerOSShape.apk'),
    'system/product/overlay/ZerOSLogo.apk':
        os.path.join(MARMITE, 'zerobrand', 'logo', 'ZerOSLogo.apk'),
    # setting the source of the ZerOS About overlay
    'system/product/overlay/ZerOSAbout.apk':
        os.path.join(HERE, 'ZerOSAbout.apk'),
    'system/product/overlay/ZerOSUpdater.apk':
        os.path.join(A5, 'zerobrand', 'direct', 'payload', 'system',
                     'product', 'overlay', 'ZerOSUpdater.apk'),

    # ZerOS Home: Lawnchair + QuickStep recents + QS tiles
    'system/priv-app/Lawnchair/Lawnchair.apk':
        os.path.join(ZERO, 'Lawnchair.apk'),
    'system/etc/permissions/privapp-permissions-lawnchair.xml':
        os.path.join(ZERO, 'privapp-permissions-lawnchair.xml'),
    'system/etc/sysconfig/lawnchair-hiddenapi-package-whitelist.xml':
        os.path.join(ZERO, 'lawnchair-hiddenapi-package-whitelist.xml'),
    'system/etc/default-permissions/default-permissions-lawnchair.xml':
        os.path.join(ZERO, 'default-permissions-lawnchair.xml'),
    'system/priv-app/ZerOSSetup/ZerOSSetup.apk':
        os.path.join(ZERO, 'ZerOSSetup.apk'),
    'system/etc/permissions/privapp-permissions-zerosetup.xml':
        os.path.join(ZERO, 'privapp-permissions-zerosetup.xml'),
    'system/product/overlay/ZerOSRecents.apk':
        os.path.join(ZERO, 'ZerOSRecents.apk'),
    'system/product/overlay/ZerOSQs.apk':
        os.path.join(ZERO, 'ZerOSQs.apk'),

    # ZerOS Lab (needs root, which Magisk provides)
    'system/product/priv-app/ZerOSLab/ZerOSLab.apk':
        os.path.join(MARMITE, 'zerolab', 'dist', 'ZerOSLab.apk'),
    'system/product/etc/permissions/privapp-permissions-zerolab.xml':
        os.path.join(MARMITE, 'zerolab', 'privapp-permissions-zerolab.xml'),

    # ZerOS Music
    'system/product/priv-app/ElevenZerOS/ElevenZerOS.apk':
        os.path.join(MARMITE, 'eleven', 'dist', 'ElevenZerOS.apk'),
    'system/product/etc/permissions/privapp_whitelist_org.zeroc.music.xml':
        os.path.join(MOBILE, 'a5xelte', 'firmware', 'zerohome',
                     'privapp_whitelist_org.zeroc.music.xml'),

    # winter wallpaper (privileged)
    'system/product/priv-app/MitaWallpaper/MitaWallpaper.apk':
        os.path.join(MARMITE, 'zerowallpaper', 'dist', 'MitaWallpaper.apk'),
    'system/product/etc/permissions/privapp-permissions-mitawallpaper.xml':
        os.path.join(A5, 'zerobrand', 'direct', 'payload', 'system',
                     'product', 'etc', 'permissions',
                     'privapp-permissions-mitawallpaper.xml'),
}

MODULE_PROP = """id=zerobrand-tk-p86
name=ZerOS I 1.0 branding (TK-P86, test)
version=1.0
versionCode=1
author=SillyTech
description=ZerOS branding on top of LineageOS 17.1 GSI. Test module.
"""

SYSTEM_PROP = """# ZerOS I 1.0 identity for TK-P86
ro.build.display.id=Zeros_TK-P86 1.0 QzeroDcszerosone eng.wth.2026.2026 test-keys
ro.build.flavor=Zeros_TK-P86
ro.product.name=Zeros_TK-P86
ro.product.system.name=Zeros_TK-P86
ro.lineage.device=tk-p86
ro.lineage.version=1.0
ro.lineage.display.version=1.0
ro.lineage.build.version=1.0
ro.lineage.releasetype=OFFICIAL
ro.build.characteristics=tablet
"""


def build():
    if os.path.isdir(STAGE):
        shutil.rmtree(STAGE)
    os.makedirs(STAGE)

    with open(os.path.join(STAGE, 'module.prop'), 'w', encoding='utf-8',
              newline='\n') as f:
        f.write(MODULE_PROP)
    with open(os.path.join(STAGE, 'system.prop'), 'w', encoding='utf-8',
              newline='\n') as f:
        f.write(SYSTEM_PROP)

    missing = []
    for dst, src in FILES.items():
        if not os.path.isfile(src):
            missing.append(src)
            continue
        target = os.path.join(STAGE, dst)
        os.makedirs(os.path.dirname(target), exist_ok=True)
        shutil.copy2(src, target)
        print('+', dst, '(%d KB)' % (os.path.getsize(src) // 1024))
    if missing:
        print('MISSING:')
        for m in missing:
            print('  ', m)
        return 1

    if os.path.exists(OUT):
        os.remove(OUT)
    cmd = [SEVEN_ZIP, 'a', '-tzip', '-mx=5', '-y', OUT, 'module.prop',
           'system.prop', 'system']
    subprocess.run(cmd, cwd=STAGE, check=True, stdout=subprocess.DEVNULL)
    print('OK:', OUT, os.path.getsize(OUT), 'bytes')
    return 0


if __name__ == '__main__':
    sys.exit(build())
