# -*- coding: utf-8 -*-
"""Собрать Magisk-модуль ZerOS I для Samsung Galaxy A5 2016 (a5xelte).

Запасной путь: основной — прямая установка в /system (папка direct/), модуль
нужен только там, где system трогать нельзя.

Модуль подменяет свойства через resetprop и накладывает файлы оверлеем
Magisk: /system/media/bootanimation.zip и /system/product/overlay/ZerOS*.apk.
Свойства и модуль — свои, оформление общее с marmite: в ZerOS один визуальный
язык, поэтому ассеты берутся из mobile/marmite/firmware/zerobrand. Анимация
пересобирается под экран A5 (1080×1920): bootanimation рисует кадры размером из
desc.txt по центру, и общие 720×1280 оставляли бы чёрные поля.

Перед сборкой (если ассетов ещё нет) выполнить в marmite:
    python firmware\\zerobrand\\bootanimation\\make_bootanimation_from_video.ps1
    powershell -File firmware\\zerobrand\\theme\\build_theme.ps1
    powershell -File firmware\\zerobrand\\logo\\build_overlay.ps1
и здесь:
    powershell -File about\\build.ps1
"""
import os
import sys
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
SHARED = os.path.normpath(os.path.join(ROOT, '..', '..', '..', 'marmite', 'firmware', 'zerobrand'))
DIST = os.path.join(ROOT, 'dist')
OUT = os.path.join(DIST, 'zerobrand-a5xelte.zip')

sys.path.insert(0, os.path.join(ROOT, 'direct'))
from patch_build_prop import TARGET  # noqa: E402  single source of the props

BOOT = os.path.join(SHARED, 'bootanimation.zip')
LOGO = os.path.join(SHARED, 'logo', 'ZerOSLogo.apk')
THEME = [os.path.join(SHARED, 'theme', name + '.apk')
         for name in ('ZerOSAccent', 'ZerOSFont', 'ZerOSShape')]
LABEL = os.path.join(ROOT, 'about', 'ZerOSAbout.apk')
UPDATER = os.path.join(ROOT, 'updater', 'ZerOSUpdater.apk')
WALLPAPER = os.path.normpath(os.path.join(SHARED, '..', 'zerowallpaper',
                                          'dist', 'MitaWallpaper.apk'))
PERMS = os.path.join(ROOT, 'wallpaper',
                     'privapp-permissions-mitawallpaper.xml')


def bootanimation(src, width, height):
    """Those same frames, but declared as the A5 screen.

    BootAnimation centres frames and draws them at the size from desc.txt, so
    the shared 720x1280 animation shows black bars on a 1080x1920 panel.
    Entries stay stored (uncompressed): bootanimation ignores deflated ones.
    """
    import io

    buf = io.BytesIO()
    with zipfile.ZipFile(src) as zin, zipfile.ZipFile(buf, 'w') as zout:
        for info in zin.infolist():
            data = zin.read(info.filename)
            if info.filename == 'desc.txt':
                data = ('%d %d 30\np 0 0 part0\n' % (width, height)).encode('ascii')
            zout.writestr(info, data)
    return buf.getvalue()


def main():
    missing = [p for p in [BOOT, LOGO, LABEL, UPDATER, WALLPAPER, PERMS]
               + THEME if not os.path.exists(p)]
    if missing:
        raise SystemExit('нет ассетов:\n  ' + '\n  '.join(missing))

    os.makedirs(DIST, exist_ok=True)
    with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED) as z:
        z.write(os.path.join(ROOT, 'module.prop'), 'module.prop')
        z.writestr('system.prop', ''.join('%s=%s\n' % kv for kv in TARGET))
        z.write(os.path.join(ROOT, 'uninstall.sh'), 'uninstall.sh')
        z.write(os.path.join(ROOT, 'post-fs-data.sh'), 'post-fs-data.sh')
        z.writestr('system/media/bootanimation.zip', bootanimation(BOOT, 1080, 1920))
        z.write(LOGO, 'system/product/overlay/ZerOSLogo.apk')
        for apk in THEME + [LABEL, UPDATER]:
            z.write(apk, 'system/product/overlay/' + os.path.basename(apk))
        z.write(WALLPAPER, 'system/product/priv-app/MitaWallpaper/MitaWallpaper.apk')
        z.write(PERMS, 'system/product/etc/permissions/'
                       'privapp-permissions-mitawallpaper.xml')
    print('OK:', OUT, os.path.getsize(OUT), 'bytes')


if __name__ == '__main__':
    main()
