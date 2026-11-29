# -*- coding: utf-8 -*-
"""Собрать Magisk-модуль брендинга ZerOS для Samsung Galaxy A5 2016 (a5xelte).

Модуль подменяет свойства через resetprop и накладывает файлы оверлеем
Magisk: /system/media/bootanimation.zip и /system/product/overlay/ZerOS*.apk.
Свойства и модуль — свои, анимация и RRO-темы общие с marmite: визуал у ZerOS
один, поэтому ассеты берутся из mobile/marmite/firmware/zerobrand.

Перед сборкой (если ассетов ещё нет) выполнить в marmite:
    python firmware\\zerobrand\\bootanimation\\make_bootanimation_from_video.ps1
    powershell -File firmware\\zerobrand\\theme\\build_theme.ps1
    powershell -File firmware\\zerobrand\\logo\\build_overlay.ps1
и здесь:
    powershell -File label\\build_label.ps1
"""
import os
import zipfile

ROOT = os.path.dirname(os.path.abspath(__file__))
SHARED = os.path.normpath(os.path.join(ROOT, '..', '..', '..', 'marmite', 'firmware', 'zerobrand'))
DIST = os.path.join(ROOT, 'dist')
OUT = os.path.join(DIST, 'zerobrand-a5xelte.zip')

BOOT = os.path.join(SHARED, 'bootanimation.zip')
LOGO = os.path.join(SHARED, 'logo', 'ZerOSLogo.apk')
THEME = [os.path.join(SHARED, 'theme', name + '.apk')
         for name in ('ZerOSAccent', 'ZerOSFont', 'ZerOSShape')]
LABEL = os.path.join(ROOT, 'label', 'ZerOSLabel.apk')


def main():
    missing = [p for p in [BOOT, LOGO, LABEL] + THEME if not os.path.exists(p)]
    if missing:
        raise SystemExit('нет ассетов:\n  ' + '\n  '.join(missing))

    os.makedirs(DIST, exist_ok=True)
    with zipfile.ZipFile(OUT, 'w', zipfile.ZIP_DEFLATED) as z:
        z.write(os.path.join(ROOT, 'module.prop'), 'module.prop')
        z.write(os.path.join(ROOT, 'system.prop'), 'system.prop')
        z.write(os.path.join(ROOT, 'uninstall.sh'), 'uninstall.sh')
        z.write(os.path.join(ROOT, 'post-fs-data.sh'), 'post-fs-data.sh')
        z.write(BOOT, 'system/media/bootanimation.zip')
        z.write(LOGO, 'system/product/overlay/ZerOSLogo.apk')
        for apk in THEME + [LABEL]:
            z.write(apk, 'system/product/overlay/' + os.path.basename(apk))
    print('OK:', OUT, os.path.getsize(OUT), 'bytes')


if __name__ == '__main__':
    main()
