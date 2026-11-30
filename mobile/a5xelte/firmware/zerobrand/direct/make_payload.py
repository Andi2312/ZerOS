# -*- coding: utf-8 -*-
"""Build the payload that install.sh writes into /system (a5xelte, TWRP).

    python make_payload.py [stock build.prop] [out dir]

Without arguments it uses direct/build.prop.stock - the stock build.prop
dumped from lineage-17.1-20220213-NIGHTLY-a5xelte - and writes to
direct/payload. To refresh the stock copy from the phone:
    adb shell su -c 'cp /system/build.prop /data/local/tmp/'
    adb pull /data/local/tmp/build.prop direct/build.prop.stock

The result mirrors the device tree, so install.sh only has to copy it:

    payload/system/build.prop
    payload/system/media/bootanimation.zip
    payload/system/product/overlay/ZerOS*.apk
    payload/install.sh
"""
import os
import shutil
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.dirname(HERE))

from make_zip import (BOOT, LABEL, LOGO, PERMS, THEME, UPDATER, WALLPAPER,
                      bootanimation)
from patch_build_prop import patch  # noqa: E402


def main():
    stock = (sys.argv[1] if len(sys.argv) > 1
             else os.path.join(HERE, 'build.prop.stock'))
    out = os.path.abspath(sys.argv[2] if len(sys.argv) > 2
                          else os.path.join(HERE, 'payload'))

    missing = [p for p in [BOOT, LOGO, LABEL, UPDATER, WALLPAPER, PERMS]
               + THEME if not os.path.exists(p)]
    if missing:
        raise SystemExit('нет ассетов:\n  ' + '\n  '.join(missing))

    if os.path.isdir(out):
        shutil.rmtree(out)
    overlay = os.path.join(out, 'system', 'product', 'overlay')
    media = os.path.join(out, 'system', 'media')
    privapp = os.path.join(out, 'system', 'product', 'priv-app', 'MitaWallpaper')
    perms = os.path.join(out, 'system', 'product', 'etc', 'permissions')
    os.makedirs(overlay)
    os.makedirs(media)
    os.makedirs(privapp)
    os.makedirs(perms)

    for src in THEME + [LOGO, LABEL, UPDATER]:
        shutil.copy2(src, overlay)
    shutil.copy2(WALLPAPER, privapp)
    shutil.copy2(PERMS, perms)

    with open(os.path.join(media, 'bootanimation.zip'), 'wb') as f:
        f.write(bootanimation(BOOT, 1080, 1920))

    with open(stock, encoding='utf-8') as f:
        props = patch(f.read())
    with open(os.path.join(out, 'system', 'build.prop'), 'w',
              encoding='utf-8', newline='\n') as f:
        f.write(props)

    shutil.copy2(os.path.join(HERE, 'install.sh'), os.path.join(out, 'install.sh'))
    os.chmod(os.path.join(out, 'install.sh'), 0o755)
    print('OK:', out)


if __name__ == '__main__':
    main()
