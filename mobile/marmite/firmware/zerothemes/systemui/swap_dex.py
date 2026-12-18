# -*- coding: utf-8 -*-
"""Собрать APK: все файлы исходного APK как есть, classes.dex — из собранного.

Подписи (META-INF/*.RSA, *.SF, MANIFEST.MF) выбрасываются: APK подписывается
заново платформенным ключом.

Использование: python swap_dex.py <исходный.apk> <собранный.apk> <выход.apk>
"""
import sys
import zipfile

SKIP = ('META-INF/CERT.RSA', 'META-INF/CERT.SF', 'META-INF/MANIFEST.MF',
        'META-INF/ANDROID.SF', 'META-INF/ANDROID.RSA')


def main():
    src, built, out = sys.argv[1], sys.argv[2], sys.argv[3]
    with zipfile.ZipFile(built) as z:
        dex = z.read('classes.dex')
    print('patched classes.dex: %d bytes' % len(dex))

    with zipfile.ZipFile(src) as zin, zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED) as zout:
        for item in zin.infolist():
            if item.filename in SKIP:
                continue
            data = dex if item.filename == 'classes.dex' else zin.read(item.filename)
            info = zipfile.ZipInfo(item.filename, item.date_time)
            info.compress_type = item.compress_type
            info.external_attr = item.external_attr
            info.internal_attr = item.internal_attr
            info.create_system = item.create_system
            zout.writestr(info, data)
    print('wrote', out)


if __name__ == '__main__':
    main()
